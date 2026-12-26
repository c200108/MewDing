package com.mengding.app.ui

import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.RectF
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * 墨池的水。不记每滴颜料的轮廓（越划点越多，最后不是卡就是碎成多边形），
 * 而是记一张格子图：水面上每一格的颜料，是从底图的哪个位置流过来的。手指推水只改附近的格子，
 * 画的时候按格子去底图取色。所以划多久工作量都一样，线条也一直是圆滑的。
 *
 * 坐标单位都是 dp，这里不碰界面，方便单测。
 * [res] 底图每 dp 几个点。
 */
class InkSim(val w: Float, val h: Float, private val res: Float, private val paper: Int) {
    val gw = ceil(w / G).toInt() + 1
    val gh = ceil(h / G).toInt() + 1
    private val mx = FloatArray(gw * gh)
    private val my = FloatArray(gw * gh)
    private val tx = FloatArray(gw * gh)
    private val ty = FloatArray(gw * gh)
    val sw = ceil(w * res).toInt()
    val sh = ceil(h * res).toInt()
    private var src = IntArray(sw * sh)
    private var spare = IntArray(sw * sh)

    init { clear() }

    fun clear() { src.fill(paper); still() }

    private fun still() { for (j in 0 until gh) for (i in 0 until gw) { mx[j * gw + i] = i * G; my[j * gw + i] = j * G } }

    private fun at(m: FloatArray, x: Float, y: Float): Float {
        val u = (x / G).coerceIn(0f, gw - 1.001f); val v = (y / G).coerceIn(0f, gh - 1.001f)
        val a = u.toInt(); val b = v.toInt(); val f = u - a; val g = v - b; val q = b * gw + a
        return (m[q] * (1 - f) + m[q + 1] * f) * (1 - g) + (m[q + gw] * (1 - f) + m[q + gw + 1] * f) * g
    }

    /** 底图在 (x,y) 处的颜色，四点混合；两个通道一起算 */
    private fun pick(x: Float, y: Float): Int {
        val u = (x * res - .5f).coerceIn(0f, sw - 1.01f); val v = (y * res - .5f).coerceIn(0f, sh - 1.01f)
        val a = u.toInt(); val b = v.toInt(); val f = ((u - a) * 256).toInt(); val g = ((v - b) * 256).toInt(); val q = b * sw + a
        val s = src
        val c0 = s[q]; val c1 = s[q + 1]; val c2 = s[q + sw]; val c3 = s[q + sw + 1]
        if (c0 == c1 && c0 == c2 && c0 == c3) return c0
        return mix(mix(c0, c1, f), mix(c2, c3, f), g)
    }

    private fun mix(a: Int, b: Int, t: Int): Int {
        val rb = (((a and M) * (256 - t) + (b and M) * t) ushr 8) and M
        val g = (((a ushr 8 and 0xFF) * (256 - t) + (b ushr 8 and 0xFF) * t) ushr 8) and 0xFF
        return OPAQUE or rb or (g shl 8)
    }

    /** 手指从 (x0,y0) 划到 (x1,y1)：拆成小步推，水才跟着手拐弯 */
    fun move(x0: Float, y0: Float, x1: Float, y1: Float) {
        val l = hypot(x1 - x0, y1 - y0)
        val n = ceil(l / max(7f, min(l / 6, 12f))).toInt().coerceIn(1, 60)   // 划得很快时一步迈大一点
        val dx = (x1 - x0) / n; val dy = (y1 - y0) / n
        for (i in 0 until n) push(x0 + dx * (i + .5f), y0 + dy * (i + .5f), dx, dy)
    }

    /** 一小团不可压缩的水流；到池边减到 0，水不会流出去 */
    private fun push(x: Float, y: Float, dx: Float, dy: Float) {
        val i0 = max(0, floor((x - R) / G).toInt()); val i1 = min(gw - 1, ceil((x + R) / G).toInt())
        val j0 = max(0, floor((y - R) / G).toInt()); val j1 = min(gh - 1, ceil((y + R) / G).toInt())
        if (i0 > i1 || j0 > j1) return
        // 手机上一帧要算十几万格：指数查表，两张格子图共用一次取点
        val gu = gw - 1.001f; val gv = gh - 1.001f; val mx = mx; val my = my
        for (j in j0..j1) {
            val py = j * G; val b = py - y; val wy = min(1f, min(py, h - py) / WALL).coerceAtLeast(0f)
            for (i in i0..i1) {
                val px = i * G; val k = j * gw + i
                val a = px - x; val q = a * a + b * b
                if (q >= R * R) { tx[k] = mx[k]; ty[k] = my[k]; continue }
                val e = EXP[(q * TABLE / (R * R)).toInt()]; val u = 1 - q / SS; val m = (a * dx + b * dy) / SS
                val wx = min(1f, min(px, w - px) / WALL).coerceAtLeast(0f)
                var fu = (px - (dx * u + a * m) * e * wx) / G; var fv = (py - (dy * u + b * m) * e * wy) / G
                if (fu < 0f) fu = 0f else if (fu > gu) fu = gu
                if (fv < 0f) fv = 0f else if (fv > gv) fv = gv
                val c = fu.toInt(); val d = fv.toInt(); val f = fu - c; val g = fv - d; val o = d * gw + c
                val w0 = (1 - f) * (1 - g); val w1 = f * (1 - g); val w2 = (1 - f) * g; val w3 = f * g
                tx[k] = mx[o] * w0 + mx[o + 1] * w1 + mx[o + gw] * w2 + mx[o + gw + 1] * w3
                ty[k] = my[o] * w0 + my[o + 1] * w1 + my[o + gw] * w2 + my[o + gw + 1] * w3
            }
        }
        for (j in j0..j1) { val o = j * gw; System.arraycopy(tx, o + i0, mx, o + i0, i1 - i0 + 1); System.arraycopy(ty, o + i0, my, o + i0, i1 - i0 + 1) }
    }

    /**
     * 滴一滴：周围的颜料被均匀推开（大理石纹的经典公式），中间是新颜色。结果存成新的底图，格子归零。
     * 分几段并行算：先对每段调 [dripRows]，再调一次 [dripDone]
     */
    fun dripRows(cx: Float, cy: Float, r: Float, color: Int, y0: Int, y1: Int) {
        val o = spare
        for (j in y0 until y1) for (i in 0 until sw) {
            val a = (i + .5f) / res - cx; val b = (j + .5f) / res - cy; val l2 = a * a + b * b; val l = sqrt(l2)
            val cover = ((r - l) * res + .5f).coerceIn(0f, 1f)
            if (cover >= 1f) { o[j * sw + i] = color; continue }
            val k = sqrt(max(0f, 1 - r * r / (l2 + 1e-6f)))
            val x = cx + a * k; val y = cy + b * k
            val c = pick(at(mx, x, y), at(my, x, y))
            o[j * sw + i] = if (cover > 0f) mix(c, color, (cover * 256).toInt()) else c
        }
    }

    fun dripDone() { val t = src; src = spare; spare = t; still() }

    /** 把第 y0..y1 行画进 out（每行 width 个点）。scale = 每 dp 几个点，ox、oy = 左上角在池子里的位置 */
    fun draw(out: IntArray, width: Int, y0: Int, y1: Int, scale: Float, ox: Float = 0f, oy: Float = 0f, outTop: Int = 0) {
        val d = 1 / scale; val q = d / 4
        for (j in y0 until y1) {
            val y = oy + (j + .5f) * d; var lastX = 0f; var lastY = 0f
            for (i in 0 until width) {
                val x = ox + (i + .5f) * d
                val u = at(mx, x, y); val v = at(my, x, y)
                var c = pick(u, v)
                // 颜色挤在一起的地方多取几个点，细丝不会断成虚线
                val dx = u - lastX; val dy = v - lastY; lastX = u; lastY = v
                if (i > 0 && dx * dx + dy * dy > 1.7f * d * d || steep(x, y, d)) {
                    val c1 = pick(at(mx, x - q, y - q), at(my, x - q, y - q)); val c2 = pick(at(mx, x + q, y - q), at(my, x + q, y - q))
                    val c3 = pick(at(mx, x - q, y + q), at(my, x - q, y + q)); val c4 = pick(at(mx, x + q, y + q), at(my, x + q, y + q))
                    c = mix(mix(c1, c2, 128), mix(c3, c4, 128), 128)
                }
                out[(j - outTop) * width + i] = c
            }
        }
    }

    /** 竖着看是不是也挤 */
    private fun steep(x: Float, y: Float, d: Float): Boolean {
        val a = (x / G).toInt().coerceIn(0, gw - 1); val b = (y / G).toInt().coerceIn(0, gh - 2); val q = b * gw + a
        val dx = (mx[q + gw] - mx[q]) / G; val dy = (my[q + gw] - my[q]) / G
        return dx * dx + dy * dy > 1.7f
    }

    companion object {
        const val G = 1.5f                       // 格子边长
        private const val SS = 34f * 34f         // 手指带动的水有多宽
        const val R = 105f                       // 再远就推不动了
        private const val WALL = 24f
        private const val M = 0xFF00FF
        private const val TABLE = 2048
        private val EXP = FloatArray(TABLE + 1) { exp(-(it + .5f) / TABLE * R * R / (2 * SS)) }
        private const val OPAQUE = 0xFF shl 24
    }
}

/**
 * 墨池的画面。水在后台线程里算、画成图，再换到前台；界面线程只贴一张图。
 * 手停、水也停下来以后后台睡着，不再刷新。用到的数组和图开头就建好，之后不再新建。
 */
class InkPool(private val density: Float, private val palette: IntArray, private val paper: Int, private val onFrame: () -> Unit) {
    private class Op(val kind: Int, val a: Float = 0f, val b: Float = 0f, val c: Float = 0f, val d: Float = 0f, val save: CompletableDeferred<Bitmap?>? = null)

    private val ops = Channel<Op>(Channel.UNLIMITED)
    private var x = 0f; private var y = 0f; private var vx = 0f; private var vy = 0f; private var at = 0L   // 只在界面线程改

    /** 前台这张图；三张轮着用，正在显示的不会被改 */
    private val lock = Any()
    private var front: Bitmap? = null
    private val paint = Paint(Paint.FILTER_BITMAP_FLAG)
    private val dst = RectF()

    fun size(w: Int, h: Int) { if (w > 0 && h > 0) ops.trySend(Op(SIZE, w / density, h / density)) }

    fun down(px: Float, py: Float, ms: Long) { at = ms; x = px / density; y = py / density; vx = 0f; vy = 0f; ops.trySend(Op(STOP)) }

    fun drag(px: Float, py: Float, ms: Long) {
        val a = px / density; val b = py / density
        // 折成每 16 毫秒走多少，高刷屏和普通屏的水一样快
        val k = 16f / (ms - at).coerceIn(4L, 100L); at = ms
        vx = vx * .5f + (a - x) * k * .5f; vy = vy * .5f + (b - y) * k * .5f
        ops.trySend(Op(MOVE, x, y, a, b)); x = a; y = b
    }

    /** 松手：水带着最后的劲再流一会儿 */
    fun up(ms: Long) {
        if (ms - at > 90) { vx = 0f; vy = 0f }   // 停住了才松手，水不再流
        val l = hypot(vx, vy); val k = if (l > 14f) 14f / l else 1f
        ops.trySend(Op(FLOW, x, y, vx * k, vy * k))
    }

    fun drip(px: Float, py: Float, r: Float, color: Int) { ops.trySend(Op(DRIP, px / density, py / density, r, color.toFloat())) }
    fun clear() { ops.trySend(Op(CLEAR)) }

    /** 按 w×h 重新画一张清楚的，铺满、居中裁；还没滴过颜料返回 null */
    suspend fun picture(w: Int, h: Int): Bitmap? = CompletableDeferred<Bitmap?>().also { ops.trySend(Op(SAVE, w.toFloat(), h.toFloat(), save = it)) }.await()

    fun draw(c: Canvas, w: Float, h: Float) = synchronized(lock) {
        front?.let { dst.set(0f, 0f, w, h); c.drawBitmap(it, null, dst, paint) }
        Unit
    }

    /** 后台一直跑着，没事做就睡；页面关掉时随协程结束 */
    suspend fun run() = withContext(Dispatchers.Default) {
        val res = min(density, 3f); val view = min(density, 2f)
        var sim: InkSim? = null; var used = false
        var bw = 0; var bh = 0; var px = IntArray(0)
        val pics = arrayOfNulls<Bitmap>(3); val old = Array(3) { IntArray(2) }; var turn = 0
        var fx = 0f; var fy = 0f; var fvx = 0f; var fvy = 0f
        var top = Float.MAX_VALUE; var end = -1f                           // 这一帧动过的行（dp）
        fun touch(a: Float, b: Float) { top = min(top, a); end = max(end, b) }
        fun shift(s: InkSim, x0: Float, y0: Float, x1: Float, y1: Float) { s.move(x0, y0, x1, y1); touch(min(y0, y1) - InkSim.R - 2, max(y0, y1) + InkSim.R + 2) }
        while (true) {
            var op: Op? = if (hypot(fvx, fvy) > .25f) ops.tryReceive().getOrNull() else ops.receive()
            val t0 = System.nanoTime()
            if (op == null) {
                sim?.let { shift(it, fx, fy, fx + fvx, fy + fvy) }
                fx += fvx; fy += fvy; fvx *= .9f; fvy *= .9f
            }
            // 划得再快，也把攒下的几段一次算完，只出一帧
            while (op != null) {
                val o = op; val s = sim
                if (o.kind != SAVE && o.kind != FLOW) { fvx = 0f; fvy = 0f }
                when (o.kind) {
                    SIZE -> if (s == null || s.w != o.a || s.h != o.b) {
                        val n = InkSim(o.a, o.b, res, paper)
                        sim = n; used = false
                        bw = ceil(o.a * view).toInt(); bh = ceil(o.b * view).toInt(); px = IntArray(bw * bh)
                        for (i in 0..2) { pics[i] = Bitmap.createBitmap(bw, bh, Bitmap.Config.ARGB_8888); old[i][0] = 0; old[i][1] = bh }
                        touch(0f, o.b)
                    }
                    MOVE -> s?.let { shift(it, o.a, o.b, o.c, o.d) }
                    FLOW -> { fx = o.a; fy = o.b; fvx = o.c; fvy = o.d }
                    DRIP -> s?.let { rows(it.sh) { a, b -> it.dripRows(o.a, o.b, o.c, palette[o.d.toInt()], a, b) }; it.dripDone(); used = true; touch(0f, it.h) }
                    CLEAR -> s?.let { it.clear(); used = false; touch(0f, it.h) }
                    SAVE -> o.save!!.complete(if (s == null || !used) null else runCatching { big(s, o.a.toInt(), o.b.toInt()) }.getOrNull())
                }
                op = if (System.nanoTime() - t0 < 12_000_000L) ops.tryReceive().getOrNull() else null
            }
            val s = sim
            if (s != null && end >= top) {
                val a = floor(top * view).toInt().coerceIn(0, bh); val b = ceil(end * view).toInt().coerceIn(a, bh)
                val buf = px; val wide = bw
                rows(b - a) { u, v -> s.draw(buf, wide, a + u, a + v, view) }
                top = Float.MAX_VALUE; end = -1f
                // 三张图各记着自己还差哪几行没更新
                for (i in 0..2) { val q = old[i]; if (q[1] <= q[0]) { q[0] = a; q[1] = b } else { q[0] = min(q[0], a); q[1] = max(q[1], b) } }
                val q = old[turn]; val pic = pics[turn]!!
                if (q[1] > q[0]) pic.setPixels(px, q[0] * bw, bw, 0, q[0], bw, q[1] - q[0])
                q[0] = 0; q[1] = 0; turn = (turn + 1) % 3
                synchronized(lock) { front = pic }
                onFrame()
            }
            delay(max(1L, 16L - (System.nanoTime() - t0) / 1_000_000))
        }
        @Suppress("UNREACHABLE_CODE") Unit
    }

    /** 把 n 行分给几个线程一起算 */
    private suspend fun rows(n: Int, body: (Int, Int) -> Unit) = coroutineScope {
        val k = if (n < 64) 1 else Runtime.getRuntime().availableProcessors().coerceIn(1, 4)
        (0 until k).map { i -> async { body(n * i / k, n * (i + 1) / k) } }.awaitAll()
        Unit
    }

    private suspend fun big(s: InkSim, w: Int, h: Int): Bitmap {
        val k = max(w / s.w, h / s.h)
        val ox = (s.w - w / k) / 2; val oy = (s.h - h / k) / 2
        val bmp = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
        val band = 256; val buf = IntArray(w * band)
        for (y in 0 until h step band) {
            val n = min(band, h - y)
            rows(n) { a, b -> s.draw(buf, w, y + a, y + b, k, ox, oy, y) }
            bmp.setPixels(buf, 0, w, 0, y, w, n)
        }
        return bmp
    }

    private companion object { const val STOP = 0; const val MOVE = 1; const val FLOW = 2; const val DRIP = 3; const val CLEAR = 4; const val SIZE = 5; const val SAVE = 6 }
}
