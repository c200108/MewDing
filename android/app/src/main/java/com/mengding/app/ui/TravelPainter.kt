package com.mengding.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import android.graphics.Rect
import android.graphics.Typeface
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 换场景走到哪一步了（纯计算，单测覆盖）。
 * 画面定住 → 铃铛弹出来「叮」一声 → 等新场景画好 → 猫头波纹推开 → 地名停一下。door = 进屋、出屋，比去别的大地图快一点。
 */
class TravelBeat(val door: Boolean) {
    /** 开始了多久（秒） */
    var t = 0f; private set
    /** 波纹推开了多久；还没推开是 -1 */
    var wave = -1f; private set
    private var shutAt = -1f

    /** 铃铛至少响完这么久才换，不然一闪就过去了 */
    val least get() = if (door) .33f else .52f
    val waveLast get() = (if (door) .50f else .66f) * 1.12f
    private val nameDelay get() = if (door) .12f else .2f
    private val nameLast get() = if (door) 1.15f else 1.5f

    /** 波纹开始推了 */
    val opening get() = wave >= 0f
    /** 波纹已经推满，新地方整个露出来了 */
    val opened get() = wave >= waveLast
    /** 波纹推到几成（0～1，两头慢中间快） */
    val open: Float get() {
        val u = (wave / waveLast).coerceIn(0f, 1f)
        return if (u < .5f) 4 * u * u * u else 1 - (-2 * u + 2).pow(3) / 2
    }
    /** 地名出来了多久；还没出来是负数 */
    val name get() = if (opening) wave - nameDelay else -1f
    /** 地名这会儿画不画：最后四分之一秒闪几下再没 */
    val nameOn get() = name >= 0f && (name < nameLast || (name < nameLast + BLINK && floor(name * 24).toInt() % 2 != 0))
    /** 该响第几声了（0 是第一声）；还没响是 -1 */
    val ring get() = if (t < FIRST) -1 else ((t - FIRST) / EVERY).toInt()
    /** 离上一声响多久了 */
    val sinceRing get() = if (t < FIRST) 0f else (t - FIRST) % EVERY

    /** 拍不到眼前的画面（个别手机）：从现在起用猫头形的口子收拢成一片深色来代替 */
    fun shut() { if (shutAt < 0) shutAt = t }
    val blind get() = shutAt >= 0
    /** 口子还剩几成（1 → 0） */
    val closing: Float get() { val u = if (blind) ((t - shutAt) / CLOSE).coerceIn(0f, 1f) else 0f; return (1 - u) * (1 - u) }
    /** 收拢好了，底下可以换了 */
    val closed get() = blind && t - shutAt >= CLOSE

    /** 往前走一步；arrived = 新场景的第一帧已经画好。返回 false = 全部演完 */
    fun step(dt: Float, arrived: Boolean): Boolean {
        val d = dt.coerceIn(0f, .05f)   // 卡了一下也不跳过去
        t += d
        if (opening) wave += d else if (arrived && t >= least) wave = 0f
        return !opened || name < nameLast + BLINK
    }

    companion object {
        const val FIRST = .1f
        const val EVERY = .95f
        const val CLOSE = .28f
        private const val BLINK = .25f
    }
}

/** 画面分成多大的格子（纯计算，单测覆盖）：一格 c 个屏幕像素，和场景本身的像素差不多粗；横 w 格、竖 h 格 */
class TravelGrid(val width: Int, val height: Int) {
    val c = max(2, (min(width, height) / 175f).roundToInt())
    val w = ceil(width / c.toFloat()).toInt()
    val h = ceil(height / c.toFloat()).toInt()

    /** 铃铛挂在哪一格：宠物头顶上面一点；没带宠物就在画面中间。x、y 是头顶在画面里的位置（0～1，左上原点），tall = 身高占画面高的比例 */
    fun spot(x: Float?, y: Float?, tall: Float): Pair<Int, Int> {
        val u = (x ?: .5f).coerceIn(.04f, .96f); val v = if (y == null) .45f else (y - tall * .46f).coerceIn(.06f, .94f)
        return (u * w).roundToInt() to (v * h).roundToInt()
    }

    /** 从第 (x, y) 格推开，要多大才盖满整个画面 */
    fun reach(x: Int, y: Int): Float =
        ceil(maxOf(hypot(x.toFloat(), y.toFloat()), hypot((w - x).toFloat(), y.toFloat()), hypot(x.toFloat(), (h - y).toFloat()), hypot((w - x).toFloat(), (h - y).toFloat()))) * TravelShapes.COVER + 6
}

/** 猫头、铃铛的像素形状（纯计算，单测覆盖）。单位都是「格」 */
object TravelShapes {
    /** 左耳朵的三个角（以猫头半径为 1，y 往下），右耳朵左右翻过来 */
    private val EAR = arrayOf(floatArrayOf(-1.19f, -.14f), floatArrayOf(-.92f, -1.20f), floatArrayOf(-.26f, -.70f))
    /** 猫头比圆多盖住、少盖住多少：半径要乘这么多才盖得满一个圆 */
    const val COVER = 1.36f
    /** 耳朵尖比半径高出多少 */
    const val TOP = 1.45f

    /** 猫头（椭圆脸加两只耳朵）在离中心 dy 格的这一行占哪几段：[左, 右) 依次写进 out，返回写了几个数 */
    fun cat(dy: Int, r: Float, out: IntArray): Int {
        if (r <= 0f) return 0
        val y = dy / r
        val a = FloatArray(6); var n = 0
        val e = 1 - abs((y - .07f) / .83f).pow(2.2f)
        if (e > 0) { val q = e.pow(1 / 2.2f) * 1.24f; a[n++] = -q; a[n++] = q }
        for (m in intArrayOf(1, -1)) {
            var k = 0; var x0 = 0f; var x1 = 0f
            for (i in 0..2) {
                val p = EAR[i]; val q = EAR[(i + 1) % 3]
                if ((p[1] <= y) != (q[1] <= y)) { val x = m * (p[0] + (q[0] - p[0]) * (y - p[1]) / (q[1] - p[1])); if (k++ == 0) x0 = x else x1 = x }
            }
            if (k == 2) { a[n++] = min(x0, x1); a[n++] = max(x0, x1) }
        }
        // 按左边排好，挨着的并成一段
        val order = (0 until n step 2).sortedBy { a[it] }
        var w = 0
        for (i in order) {
            val l = (a[i] * r).roundToInt(); val h = (a[i + 1] * r).roundToInt()
            if (w > 0 && l <= out[w - 1]) out[w - 1] = max(out[w - 1], h) else { out[w++] = l; out[w++] = h }
        }
        return w
    }

    const val N = 28
    /** 猫耳朵金铃铛，N×N 格，0 = 空 */
    val BELL: IntArray by lazy {
        val o = 0xFF5A371F.toInt(); val hi = 0xFFFFF0B4.toInt(); val b = 0xFFFBCF56.toInt(); val c = 0xFFE8A534.toInt(); val d = 0xFFBB7424.toInt()
        val pink = 0xFFF79A9C.toInt(); val dark = 0xFF3B2416.toInt()
        val g = IntArray(N * N)
        fun put(x: Int, y: Int, v: Int) { if (x in 0 until N && y in 0 until N) g[y * N + x] = v }
        val cx = 13.5f; val cy = 16.5f; val r = 9.2f
        fun inside(px: Float, py: Float, t: Array<FloatArray>): Boolean {
            fun s(a: FloatArray, q: FloatArray) = (px - q[0]) * (a[1] - q[1]) - (a[0] - q[0]) * (py - q[1])
            val k = floatArrayOf(s(t[0], t[1]), s(t[1], t[2]), s(t[2], t[0]))
            return k.all { it >= 0 } || k.all { it <= 0 }
        }
        for (m in intArrayOf(-1, 1)) {
            val ear = arrayOf(floatArrayOf(cx + m * 9.4f, cy - 3), floatArrayOf(cx + m * 8.2f, cy - 13), floatArrayOf(cx + m * 1.6f, cy - 8))
            val inn = arrayOf(floatArrayOf(cx + m * 7.8f, cy - 6), floatArrayOf(cx + m * 7.4f, cy - 10.4f), floatArrayOf(cx + m * 4f, cy - 8))
            for (y in 0 until N) for (x in 0 until N) if (inside(x.toFloat(), y.toFloat(), ear)) put(x, y, if (inside(x.toFloat(), y.toFloat(), inn)) pink else if (m < 0) b else c)
        }
        for (y in 0 until N) for (x in 0 until N) {
            val dx = x - cx; val dy = y - cy
            if (hypot(dx, dy) > r) continue
            val l = (-dx * .6f - dy * .8f) / r
            put(x, y, if (l > .55f) hi else if (l > 0f) b else if (l > -.5f) c else d)
        }
        for (x in 0 until N) { val e = abs(x - cx); if (e < 9) { put(x, 17, d); put(x, 18, if (e < 6) b else c) } }                      // 腰线
        for ((x, y) in listOf(13 to 21, 14 to 21, 12 to 20, 13 to 20, 14 to 20, 15 to 20, 13 to 22, 14 to 22, 13 to 23, 14 to 23, 13 to 24, 14 to 24)) put(x, y, dark)   // 出声的小口
        for ((x, y) in listOf(9 to 11, 10 to 10, 11 to 10, 9 to 12, 8 to 13)) put(x, y, hi)
        for ((x, y) in listOf(13 to 6, 14 to 6, 12 to 5, 15 to 5, 12 to 4, 15 to 4, 13 to 3, 14 to 3)) put(x, y, d)                       // 顶上的小环
        val body = g.copyOf()
        for (y in 0 until N) for (x in 0 until N) if (body[y * N + x] == 0) {
            val near = listOf(1 to 0, -1 to 0, 0 to 1, 0 to -1).any { (a, k) -> x + a in 0 until N && y + k in 0 until N && body[(y + k) * N + x + a] != 0 }
            if (near) put(x, y, o)
        }
        g
    }
}

/** 换场景的画面：全部按格子现画，不用图片，也没有加载页。画在一层单独的画布上，猫头里面清成透明，露出底下的新场景 */
class TravelPainter(face: Typeface?) {
    private var c = 2; private var w = 0; private var h = 0

    private val fill = Paint().apply { isAntiAlias = false }
    private val wipe = Paint().apply { isAntiAlias = false; xfermode = PorterDuffXfermode(PorterDuff.Mode.CLEAR) }
    private val photo = Paint()
    private val ink = Paint().apply { isAntiAlias = false; isSubpixelText = false; typeface = face }
    private val box = Rect()
    private val outer = IntArray(6); private val inner = IntArray(6)

    /** 画一帧。snap = 定住的那一帧（还没拍好、拍不到是 null）；(x, y) = 铃铛在哪一格，见 [TravelGrid.spot]；big = 展开的全景（地名大一号） */
    fun draw(cv: Canvas, grid: TravelGrid, beat: TravelBeat, snap: Bitmap?, x: Int, y: Int, name: String, big: Boolean) {
        c = grid.c; w = grid.w; h = grid.h
        val full = grid.reach(x, y)
        if (!beat.opened) {
            box.set(0, 0, grid.width, grid.height)
            if (snap != null) cv.drawBitmap(snap, null, box, photo)
            else if (beat.blind) { fill.color = NIGHT; cv.drawRect(box, fill); if (!beat.opening) hole(cv, x, y, beat.closing * full) }
            if (beat.opening) {
                val r = beat.open * full; val k = (r / 40).coerceIn(0f, 1f); val th = 2 + k.roundToInt()
                hole(cv, x, y, r)
                band(cv, x, y, r + th, th, CREAM, 1f); band(cv, x, y, r + th * 2, th, GOLD, 1f)
                band(cv, x, y, r + 13 + k * 9, 1, CREAM, .75f); band(cv, x, y, r + 24 + k * 16, 1, CREAM, .4f)
            }
            val t = beat.t; val q = beat.sinceRing
            if (!beat.opening && t > TravelBeat.FIRST) for (i in 0..2) {
                val u = (q - i * .11f) / .5f
                if (u > 0 && u < 1) echo(cv, x, y, 17 + (1 - (1 - u).pow(3)) * 20, if (i == 0) GOLD else CREAM, 1 - u)
            }
            if (!beat.opening || beat.wave < .16f) {
                val grow = if (t < .10f) .4f + t * 7.5f else if (t < .18f) 1.15f - (t - .10f) * 1.9f else 1f
                bell(cv, x, y - 16, if (t < TravelBeat.FIRST) 0f else sin(q * 17) * .46f * exp(-q * 3.4f), if (beat.opening) max(.3f, 1 - beat.wave * 3) else grow)
            }
        }
        if (beat.nameOn) title(cv, grid, name, beat.name, big)
    }

    private fun cells(cv: Canvas, x0: Int, x1: Int, y: Int, p: Paint) {
        val a = max(0, x0); val b = min(w, x1)
        if (b > a && y in 0 until h) cv.drawRect((a * c).toFloat(), (y * c).toFloat(), (b * c).toFloat(), ((y + 1) * c).toFloat(), p)
    }

    private fun hole(cv: Canvas, bx: Int, by: Int, r: Float) {
        if (r <= 0f) return
        for (y in max(0, by - ceil(r * TravelShapes.TOP).toInt())..min(h - 1, by + ceil(r).toInt())) {
            val n = TravelShapes.cat(y - by, r, outer)
            for (i in 0 until n step 2) cells(cv, bx + outer[i], bx + outer[i + 1], y, wipe)
        }
    }

    /** 猫头形的一圈边，th 格宽 */
    private fun band(cv: Canvas, bx: Int, by: Int, r: Float, th: Int, color: Int, alpha: Float) {
        if (r < 2f) return
        fill.color = color; fill.alpha = (alpha * 255).roundToInt()
        for (y in max(0, by - ceil(r * TravelShapes.TOP).toInt())..min(h - 1, by + ceil(r).toInt())) {
            val m = TravelShapes.cat(y - by, r - th, inner); val n = TravelShapes.cat(y - by, r, outer)
            for (i in 0 until n step 2) {
                var from = outer[i]; val to = outer[i + 1]
                for (j in 0 until m step 2) {
                    if (inner[j + 1] <= from || inner[j] >= to) continue
                    if (inner[j] > from) cells(cv, bx + from, bx + inner[j], y, fill)
                    from = max(from, inner[j + 1])
                }
                if (from < to) cells(cv, bx + from, bx + to, y, fill)
            }
        }
        fill.alpha = 255
    }

    /** 铃铛两边「( )」形的响声 */
    private fun echo(cv: Canvas, cx: Int, cy: Int, r: Float, color: Int, alpha: Float) {
        fill.color = color; fill.alpha = (alpha * 255).roundToInt().coerceIn(0, 255)
        for (dy in -(r * .72f).toInt()..(r * .72f).toInt()) {
            val b = sqrt(r * r - dy * dy).roundToInt(); val s = (r - 1) * (r - 1) - dy * dy; val a = if (s > 0) sqrt(s).roundToInt() else 0
            cells(cv, cx - b, cx - a, cy + dy, fill); cells(cv, cx + a, cx + b, cy + dy, fill)
        }
        fill.alpha = 255
    }

    /** 绕顶上的小环摆动，逐格取样，歪着也还是像素块 */
    private fun bell(cv: Canvas, cx: Int, cy: Int, ang: Float, scale: Float) {
        val co = cos(ang); val si = sin(ang); val r = ceil(34 * scale).toInt(); val g = TravelShapes.BELL; val n = TravelShapes.N
        for (y in -6..r) {
            var from = 0; var cur = 0
            for (x in -r..r + 1) {
                val u = ((x * co + y * si) / scale + 13.5f).roundToInt(); val v = ((-x * si + y * co) / scale + 3).roundToInt()
                val q = if (x <= r && u in 0 until n && v in 0 until n) g[v * n + u] else 0
                if (q != cur) { if (cur != 0) { fill.color = cur; cells(cv, cx + from, cx + x, cy + y, fill) }; cur = q; from = x }
            }
        }
    }

    /** 地名：一个字一个字跳出来，深色描边 */
    private fun title(cv: Canvas, grid: TravelGrid, s: String, t: Float, big: Boolean) {
        val f = if (big) 2 * c else max(2, (1.5f * c).roundToInt())   // 字的一格有几个屏幕像素
        val z = 12 * f; val step = z + f; val left = (grid.width - (step * s.length - f)) / 2
        val base = (grid.height * (if (big) .20f else .27f)).roundToInt() + z / 3
        ink.textSize = z.toFloat()
        for (pass in 0..1) s.forEachIndexed { i, ch ->
            val u = (t - i * .05f) / .16f
            if (u <= 0f) return@forEachIndexed
            val dy = if (u < 1f) ((1 - u).pow(3) * 5).roundToInt() * f else 0
            val x = (left + i * step).toFloat(); val y = (base + dy).toFloat()
            if (pass == 0) { ink.color = BARK; for (o in OUTLINE) cv.drawText(ch.toString(), x + o.first * c, y + o.second * c, ink) }
            else { ink.color = CREAM; cv.drawText(ch.toString(), x, y, ink) }
        }
    }

    companion object {
        private const val GOLD = 0xFFF7BD45.toInt()
        private const val CREAM = 0xFFFFF4D8.toInt()
        private const val BARK = 0xFF4A2D1C.toInt()
        private const val NIGHT = 0xFF2A2233.toInt()
        private val OUTLINE = listOf(-1 to -1, 0 to -1, 1 to -1, -1 to 0, 1 to 0, -1 to 1, 0 to 1, 1 to 1, -1 to 2, 0 to 2, 1 to 2)
    }
}
