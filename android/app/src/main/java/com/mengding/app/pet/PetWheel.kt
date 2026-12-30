package com.mengding.app.pet

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.DashPathEffect
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import androidx.core.graphics.PathParser
import com.mengding.app.data.ConfigState
import com.mengding.app.logic.Catalog
import com.mengding.app.logic.PetGrowth
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.asin
import kotlin.math.atan2
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * 桌面宠物长按转盘里有什么。要加减、换顺序、改名字，只改这一处。
 * 一格要装更多内容：在 [PAGES] 里加一层，键就是那一格的 key，点它就展开；最后放一个 [BACK] 用来返回（点中间的宠物也能返回）。
 */
object WheelMenu {
    /** lock 不为空 = 还没学会：图标变淡、加小锁，下面写条件。more = 点了展开下一层 */
    data class Item(val key: String, val label: String, val lock: String? = null, val more: Boolean = false)
    /** 一层转盘，从上到下（朝上、朝下开时从左到右）；soft 以后的几格底色深一点 */
    class Page(val keys: List<String>, val soft: Int, val parent: String? = null)

    const val ROOT = ""
    const val BACK = "back"
    const val MORE = "more"
    val PAGES = mapOf(
        ROOT to Page(listOf("feed", "drink", "todo", "act", "sleep", "hide", "away"), 4),
        "act" to Page(listOf("roll", "combo", "spin", "bow", "easter", BACK), 5, ROOT),
    )
    /** 要学会才能用的动作，对应 Catalog.unlocks 里的等级 */
    private val LEVEL = mapOf("roll" to 0, "spin" to 1, "bow" to 2, "easter" to 3)

    private fun label(key: String, sleeping: Boolean) = when (key) {
        "feed" -> tr("喂食"); "drink" -> tr("饮水"); "roll" -> tr("打滚"); "combo" -> tr("连招"); "spin" -> tr("转圈")
        "bow" -> tr("作揖"); "easter" -> tr("彩蛋"); "todo" -> tr("待办"); "act" -> tr("动作"); BACK -> tr("返回"); MORE -> tr("更多"); "hide" -> tr("躲起来"); "away" -> tr("收起")
        else -> if (sleeping) tr("叫醒") else tr("哄睡")
    }

    fun items(st: ConfigState, keys: List<String>, today: java.time.LocalDate = Time.today()): List<Item> {
        val pet = PetSim.outing(st)
        val level = pet?.let { Catalog.level(it.exp) } ?: 0
        return keys.map { k ->
            val need = LEVEL[k]?.let { Catalog.unlocks[it].first }
            val lock = when {
                need != null && level < need -> tr("{0} 级", need)
                k == "combo" && (pet == null || PetGrowth.stage(PetGrowth.bond(pet, today)) < PetGrowth.COMBO_STAGE) -> tr("形影不离")
                else -> null
            }
            Item(k, label(k, pet?.sleeping == true), lock, k == MORE || (k != ROOT && k in PAGES))
        }
    }

    /** 角落里只露得出 room 格：放不下就分几批，每批最后一格换成「更多」 */
    fun batches(keys: List<String>, room: Int): List<List<String>> {
        if (keys.size <= room || room < 2) return listOf(keys.take(maxOf(room, 1)))
        return listOf(keys.take(room - 1) + MORE) + batches(keys.drop(room - 1), room)
    }
}

/**
 * 转盘的几何（纯计算，单位 dp）：屏幕边上的半个圆盘，宠物坐在中间的垫子上，外面一圈七个格位。
 * 宠物在哪圆盘就在哪，宠物不挪；圆心在宠物背后、屏幕边外面一点。宠物的画面宽，圆盘就放大一点，
 * 让它离垫子的边线至少 4；放大到屏幕三分之一宽还不够，就不放大、改成圆心往宠物那边挪。格位是固定的，露不全的那几个不用（见 [WheelMenu.batches]）。
 */
object WheelLayout {
    /** 底盘、格子外沿、格子内沿、垫子的半径 */
    const val RB = 121f; const val R1 = 117.5f; const val R0 = 72.5f; const val HUB = 68.5f
    /** 圆心在宠物中心往边上多远：宠物贴着边时，圆心正好在边外 3 */
    const val BACK_OFF = 39f
    const val SLOTS = 7
    /** 七格一共张开多少度的一半 */
    private const val HALF = 88f
    /** 底盘外面还有暗边和投影 */
    const val EDGE = 6f
    private const val SIDE_FIRST = 24f

    data class Insets(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)
    data class Box(val l: Float, val t: Float, val r: Float, val b: Float)
    /** slot：第几个格位；a0、a1 是屏幕上的角度（0 右、90 下） */
    data class Sector(val slot: Int, val a0: Float, val a1: Float) {
        val mid get() = (a0 + a1) / 2
    }
    /** face：朝哪边开（0 右、90 下、180 左、-90 上）；sectors：露得全、能用的格位，从上到下（从左到右）；clip：圆盘画在这个范围里 */
    /** k：放大几倍，上面那几个半径都要乘它；off：宠物中心离圆心多远 */
    data class Wheel(val cx: Float, val cy: Float, val face: Int, val sectors: List<Sector>, val clip: Box, val k: Float = 1f, val off: Float = BACK_OFF) {
        /** 点在第几个能用的格位上；中间的垫子、缝隙和外面都是 -1 */
        fun hit(x: Float, y: Float): Int {
            val d = hypot(x - cx, y - cy)
            if (d < R0 * k - 2 || d > RB * k + 2 || x < clip.l || x > clip.r || y < clip.t || y > clip.b) return -1
            val a = Math.toDegrees(atan2((y - cy).toDouble(), (x - cx).toDouble())).toFloat()
            return sectors.indexOfFirst { s -> generateSequence(a - 720) { it + 360 }.take(5).any { it >= s.a0 && it < s.a1 } }
        }
        fun onPad(x: Float, y: Float) = hypot(x - cx, y - cy) <= HUB * k && x in clip.l..clip.r && y in clip.t..clip.b
        fun center(i: Int): Pair<Float, Float> = sectors[i].let { s ->
            val t = Math.toRadians(s.mid.toDouble()); val r = (R0 + R1) / 2 * k; cx + r * cos(t).toFloat() to cy + r * sin(t).toFloat()
        }
    }

    /** 垫子的边线画在边里面 3 左右，宠物离它还要 4 */
    const val AIR = 7f
    /** 放大几倍、圆心往里挪多少。pts：宠物画面的轮廓点（相对宠物中心，x、y 挨着放） */
    private fun fit(pts: FloatArray, face: Int, w: Float, h: Float): Pair<Float, Float> {
        if (pts.isEmpty()) return 1f to 0f
        val sideways = face == 0 || face == 180
        // 左右两边按难放的那边算，贴哪边圆盘都一样大
        fun need(off: Float) = (pts.indices step 2).maxOf { if (sideways) hypot(abs(pts[it]) + off, pts[it + 1]) else hypot(pts[it], pts[it + 1] + if (face == 90) off else -off) } + AIR
        val most = if (sideways) minOf((w / 3 + 3) / RB, h / 2 / (RB * 2)).coerceAtLeast(1f) else 1f
        val k = need(BACK_OFF) / HUB
        if (k <= most + .005f) return k.coerceIn(1f, most) to 0f
        val room = if (sideways) (w / 3 - RB + 3).coerceIn(0f, 24f) else 24f
        var s = 0f
        while (s < room && need(BACK_OFF - s) > HUB) s = minOf(s + .5f, room)
        return 1f to s
    }

    /** px、py：宠物中心；w、h：屏幕；ins：状态栏、挖孔、导航栏要让开多少；pts：宠物画面的轮廓点 */
    fun place(px: Float, py: Float, w: Float, h: Float, ins: Insets = Insets(), pts: FloatArray = FloatArray(0)): Wheel {
        val l = ins.left; val t = ins.top; val r = w - ins.right; val b = h - ins.bottom
        // 角落里两条边差不多近时算左右边：宠物平时就贴着左右
        val face = listOf(px - l to 0, r - px to 180, py - t + SIDE_FIRST to 90, b - py + SIDE_FIRST to -90).minBy { it.first }.second
        val sideways = face == 0 || face == 180
        val (big, move) = fit(pts, face, w, h); val off = BACK_OFF - move
        val cx = when (face) { 0 -> px - off; 180 -> px + off; else -> px }
        val cy = when (face) { 90 -> py - off; -90 -> py + off; else -> py }
        // 圆心挪进屏幕里以后露出来不止半圈，两头的格子跟着伸到屏幕边
        val half = HALF + Math.toDegrees(asin((move / R1).toDouble())).toFloat()
        val q = 2 * half / SLOTS
        val all = (0 until SLOTS).map { i ->
            val a = -half + i * q; val c = a + q
            // 第一格总在最上面 / 最左边
            if (face == 180 || face == 90) Sector(i, face - c, face - a) else Sector(i, face + a, face + c)
        }
        // 靠着的那条边不用查：格子本来就从边上开始
        val ok = all.filter { s ->
            (0..8).all { k -> listOf(R0 * big, R1 * big).all { rr ->
                val a = Math.toRadians((s.a0 + (s.a1 - s.a0) * k / 8).toDouble())
                if (sideways) (cy + rr * sin(a).toFloat()) in t..b else (cx + rr * cos(a).toFloat()) in l..r
            } }
        }
        // 背后切平；底下、旁边是按键导航栏时到它为止，细细的手势条不用让
        val low = if (ins.bottom > 30) b else h
        val clip = Box(if (face == 0) maxOf(px - 36, 0f) else 0f, if (face == 90) maxOf(py - 36, 0f) else 0f, if (face == 180) minOf(px + 36, w) else w - ins.right, if (face == -90) minOf(py + 36, h) else low)
        return Wheel(cx, cy, face, ok, clip, big, off)
    }

    /** 开着转盘时那句提示（bw × bh）放哪，返回左上角：先放转盘上面，放不下放下面，横屏放旁边，总之不和转盘叠在一起 */
    fun tip(q: Wheel, bw: Float, bh: Float, w: Float, h: Float, ins: Insets = Insets()): Pair<Float, Float> {
        val far = RB * q.k + EDGE + 10
        val l = ins.left + 8; val t = ins.top + 8; val r = w - ins.right - 8 - bw; val b = h - ins.bottom - 8 - bh
        fun into(v: Float, lo: Float, hi: Float) = if (hi < lo) lo else v.coerceIn(lo, hi)
        val x = into(q.cx - bw / 2, l, r); val y = into(q.cy - bh / 2, t, b)
        val up = q.cy - far - bh; val down = q.cy + far; val left = q.cx - far - bw; val right = q.cx + far
        return when { up >= t -> x to up; down <= b -> x to down; left >= l -> left to y; right <= r -> right to y; else -> x to t }
    }
}

/** 转盘怎么画：四种界面风格各一套颜色和边框，照定稿图来。整个盘先画成一张图，选中变了才重画 */
class WheelArt(ctx: Context, private val density: Float) {
    private class Look(val plate: Int, val lip: Int, val a: Int, val b: Int, val ink: Int, val on: Int, val onLip: Int, val onInk: Int, val round: Float)
    private class F(d: String, val color: Int, val width: Float = 0f) { val path: Path = PathParser.createPathFromPathData(d)!! }

    private var bmp: Bitmap? = null
    private var key: Any? = null
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val blit = Paint()

    fun recycle() { bmp = null; key = null }

    /** items 按 w.sectors 的顺序，少的格位画成空格；soft：从第几项起底色深一点；feet：宠物的脚朝哪边（0 下、90 左、180 上、270 右） */
    fun draw(canvas: Canvas, w: WheelLayout.Wheel, items: List<WheelMenu.Item>, soft: Set<String>, style: String, sel: Int, feet: Float, face: Typeface?) {
        val look = LOOKS[style] ?: LOOKS.getValue("line")
        val pixel = style == "pixel"
        // 像素风：4 个点画 3dp，再不插值放大
        val unit = (if (pixel) .75f else density) * w.k
        val id = listOf(w, items, style, sel, feet)
        if (id != key || bmp == null) {
            val n = ceil(REACH * 2 * unit).toInt()
            val b = bmp?.takeIf { it.width == n }?.also { it.eraseColor(0) } ?: Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.scale(unit, unit); c.translate(REACH, REACH)
            paint(c, w, items, soft, style, look, sel, feet)
            bmp = b; key = id
        }
        val px = w.cx * density; val py = w.cy * density; val r = REACH * density * w.k
        canvas.save()
        canvas.clipRect(w.clip.l * density, w.clip.t * density, w.clip.r * density, w.clip.b * density)
        blit.isFilterBitmap = !pixel
        canvas.drawBitmap(bmp!!, null, RectF(px - r, py - r, px + r, py + r), blit)
        // 字单独画，像素风也保持清楚
        text.typeface = Typeface.create(face ?: Typeface.DEFAULT, if (style == "line") Typeface.NORMAL else Typeface.BOLD)
        items.forEachIndexed { i, it ->
            val s = w.sectors.getOrNull(i) ?: return@forEachIndexed
            val on = i == sel && it.lock == null; val at = pos(s, w.face); val x = at.first * w.k; val y = at.second * w.k
            val label = it.lock ?: if (it.more) it.label + "›" else it.label
            text.color = if (on) look.onInk else if (it.lock != null) look.ink and 0xFFFFFF or (0x8C shl 24) else look.ink
            // 四个字以上断成两行，英文有空格的也断；还宽就缩小，不压到格子线
            val lines = twoLines(label)
            text.textSize = (if (lines.size > 1) 8.6f else if (it.label.length > 2) 9.2f else 10f) * density
            val max = (if (label.length > 8) 31 else 36) * w.k * density
            lines.maxOf { l -> text.measureText(l) }.let { m -> if (m > max) text.textSize = (text.textSize * max / m).coerceAtLeast(6f * density) }
            val first = y + if (lines.size > 1) 8.5f else 13.5f
            lines.forEachIndexed { n, l -> canvas.drawText(l, px + x * density, py + first * density + n * text.textSize * 1.02f, text) }
        }
        canvas.restore()
    }

    private fun twoLines(t: String): List<String> = when {
        t.any { it == ' ' } && t.length > 7 -> t.lastIndexOf(' ').let { listOf(t.take(it), t.drop(it + 1)) }
        t.length >= 4 && t.all { it > '\u2E7F' } -> listOf(t.take(t.length / 2), t.drop(t.length / 2))
        else -> listOf(t)
    }

    private fun pos(s: WheelLayout.Sector, face: Int): Pair<Float, Float> {
        val a = Math.toRadians(s.mid.toDouble()); val r = (WheelLayout.R0 + WheelLayout.R1) / 2
        // 两头的格子往里收一点，字不贴着屏幕边
        val x = r * cos(a).toFloat() + if (s.slot % (WheelLayout.SLOTS - 1) != 0) 0f else when (face) { 180 -> -2.5f; 0 -> 2.5f; else -> 0f }
        return x to r * sin(a).toFloat()
    }

    private val fill = Paint(); private val line = Paint().apply { this.style = Paint.Style.STROKE }

    private fun Canvas.disc(r: Float, color: Int, x: Float = 0f, y: Float = 0f) { fill.color = color; drawCircle(x, y, r, fill) }
    private fun Canvas.ring(r: Float, color: Int, w: Float, x: Float = 0f, y: Float = 0f) { line.color = color; line.strokeWidth = w; drawCircle(x, y, r, line) }
    private fun Canvas.dash(r: Float, color: Int, w: Float, on: Float, off: Float, y: Float = 0f) {
        line.pathEffect = DashPathEffect(floatArrayOf(on, off), 0f); line.strokeCap = Paint.Cap.ROUND; ring(r, color, w, 0f, y); line.pathEffect = null; line.strokeCap = Paint.Cap.BUTT
    }
    /** 圆里铺网点 */
    private fun Canvas.dots(r: Float, step: Float, size: Float, color: Int) {
        fill.color = color; val n = (r / step).toInt() + 1
        for (i in -n..n) for (j in -n..n) { val x = i * step + if (j % 2 == 0) 0f else step / 2; val y = j * step; if (hypot(x, y) < r - size) drawCircle(x, y, size, fill) }
    }

    private fun paint(c: Canvas, w: WheelLayout.Wheel, items: List<WheelMenu.Item>, soft: Set<String>, style: String, t: Look, sel: Int, feet: Float) {
        val aa = style != "pixel"; val rb = WheelLayout.RB; val rh = WheelLayout.HUB
        fill.isAntiAlias = aa; line.isAntiAlias = aa; line.pathEffect = null; line.strokeCap = Paint.Cap.BUTT
        when (style) {
            "cream" -> { c.disc(rb, 0xFFC99A62.toInt(), 0f, 4f); c.disc(rb, t.plate); c.dash(rb - 3.2f, 0xFFFAE4C2.toInt(), 1.7f, .1f, 6.4f) }
            "comic" -> { c.disc(rb + 1.5f, t.lip, if (w.face == 0) 1f else -1f, 5f); c.disc(rb + 1.5f, t.lip); c.disc(rb - 1.5f, t.plate); c.dots(rb - 1.5f, 5f, .8f, 0xFFE8B53A.toInt()) }
            "line" -> { c.disc(rb, 0xFFF6C9A6.toInt(), 1f, 5f); c.disc(rb, t.plate); c.ring(rb, t.lip, 1.3f) }
            else -> { c.disc(rb + 1, t.lip); c.disc(rb - 1.5f, 0xFFB97F4E.toInt()); c.disc(rb - 3.5f, t.plate) }
        }
        w.sectors.forEachIndexed { i, s ->
            val item = items.getOrNull(i)
            val on = item != null && i == sel && item.lock == null
            val rr = t.round
            val d = wedge(WheelLayout.R0 + rr + 1, WheelLayout.R1 - rr - 1.5f, s.a0, s.a1, 1.3f + rr)
            val f = if (on) t.on else if (item == null || item.key in soft) t.b else t.a
            val e = if (on) t.onLip else t.lip
            line.strokeJoin = Paint.Join.ROUND
            fun slab(color: Int, extra: Float = 0f) { fill.color = color; c.drawPath(d, fill); line.color = color; line.strokeWidth = 2 * rr + extra; c.drawPath(d, line) }
            // 空着的格位：只留一块淡淡的底
            val ghost = if (item == null) c.saveLayerAlpha(-REACH, -REACH, REACH, REACH, 0x70) else -1
            when (style) {
                "cream" -> { c.save(); c.translate(0f, 2f); slab(e); c.restore(); slab(f) }
                "pixel" -> { fill.color = f; c.drawPath(d, fill); line.strokeJoin = Paint.Join.MITER; line.color = t.lip; line.strokeWidth = 2.2f; c.drawPath(d, line) }
                else -> { slab(e, if (style == "comic") 3.4f else 1.9f); slab(f) }
            }
            if (ghost >= 0) { c.restoreToCount(ghost); return@forEachIndexed }
            item!!
            val (x, y) = pos(s, w.face)
            val locked = item.lock != null
            val up = if (twoLines(item.lock ?: item.label).size > 1) 11f else 7f
            if (on) c.disc(12f, 0xFFFFF8EA.toInt(), x, y - up)
            if (locked) c.saveLayerAlpha(x - 20, y - 26, x + 20, y + 10, 0x66)
            icon(c, item.key, x, y - up, if (on) 18f else 20f, style)
            if (locked) { c.restore(); lock(c, x + 10, y + 2 - up, t) }
        }
        // 垫子：和底盘是同一块料
        when (style) {
            "cream" -> { c.disc(rh, 0xFFD9AB74.toInt()); c.disc(rh - 1.5f, 0xFFFFF3DF.toInt(), 0f, 2.5f); c.dash(rh - 3f, 0xFFECD0A4.toInt(), 1.5f, 4f, 4f, 2.5f) }
            "comic" -> { c.disc(rh, t.lip); c.disc(rh - 3, 0xFFFFF6DC.toInt()); c.dots(rh - 3, 4.6f, 1f, 0xBFF3B9A0.toInt()) }
            "line" -> { c.disc(rh, 0xFFFFFDF8.toInt()); c.ring(rh, t.lip, 1.2f); c.dash(rh - 3, 0xFFF0B48C.toInt(), 1.1f, 5f, 3.5f) }
            else -> {
                c.disc(rh + 1, t.lip); c.disc(rh - 1.5f, 0xFFB97F4E.toInt()); c.disc(rh - 3.5f, 0xFFE9C98F.toInt())
                fill.color = 0xFFD4AB6A.toInt()
                for (k in 0 until 9) { val y = -60f + k * 14; val r = rh - 3.5f; if (abs(y) < r) { val x = sqrt(r * r - y * y); c.drawRect(-x, y, x, y + 1.5f, fill) } }
                c.ring(rh - 2.6f, t.lip, 1.5f)
            }
        }
        // 宠物脚下的影子，跟着它踩的那条边转
        val a = Math.toRadians(w.face.toDouble())
        c.save(); c.translate(w.off / w.k * cos(a).toFloat(), w.off / w.k * sin(a).toFloat()); c.scale(1 / w.k, 1 / w.k); c.rotate(feet)
        fun oval(color: Int, h: Float) { fill.color = color; c.drawOval(RectF(-25f, 27 - h, 25f, 27 + h), fill) }
        when (style) {
            "cream" -> oval(0xFFE3BF8E.toInt(), 5f); "comic" -> oval(t.lip, 4.5f); "line" -> oval(0xFFF6D9C0.toInt(), 4f); else -> oval(0xFFA9743F.toInt(), 4.5f)
        }
        c.restore()
    }

    /** 小锁：叠在变淡的图标右下角 */
    private fun lock(c: Canvas, x: Float, y: Float, t: Look) {
        c.save(); c.translate(x, y)
        line.strokeCap = Paint.Cap.BUTT; line.color = t.ink; line.strokeWidth = 1.8f
        c.drawArc(RectF(-2.8f, -6.5f, 2.8f, -.5f), 180f, 180f, false, line); c.drawLine(-2.8f, -3.6f, -2.8f, 0f, line); c.drawLine(2.8f, -3.6f, 2.8f, 0f, line)
        fill.color = t.ink; c.drawRoundRect(RectF(-5f, -1.5f, 5f, 6f), 1.6f, 1.6f, fill)
        fill.color = 0xFFF7C548.toInt(); c.drawCircle(0f, 2.1f, 1.4f, fill)
        c.restore()
    }

    private fun icon(c: Canvas, name: String, x: Float, y: Float, size: Float, style: String) {
        val parts = ICONS[name] ?: return
        c.save(); c.translate(x - size / 2, y - size / 2); c.scale(size / 32, size / 32)
        val ink = when (style) { "comic" -> 0xFF3B2A2A.toInt(); "line" -> 0xFF4A4046.toInt(); else -> 0xFF4A2F20.toInt() }
        val ow = when (style) { "comic" -> 2.2f; "line" -> 1.5f; "pixel" -> 2.4f; else -> 0f }
        line.strokeJoin = Paint.Join.ROUND; line.strokeCap = Paint.Cap.ROUND
        fun stroke(p: Path, color: Int, w: Float) { line.color = color; line.strokeWidth = w; c.drawPath(p, line) }
        // 漫画：外面一圈白边；奶油：下面一层淡影
        if (style == "comic") parts.forEach { q -> if (q.width == 0f) { fill.color = Color.WHITE; c.drawPath(q.path, fill) }; stroke(q.path, Color.WHITE, q.width + 7) }
        if (style == "cream") {
            c.saveLayerAlpha(-4f, -4f, 36f, 38f, 0x47); c.translate(0f, 1.6f)
            parts.forEach { q -> if (q.width == 0f) { fill.color = SHADE; c.drawPath(q.path, fill); stroke(q.path, SHADE, .8f) } else stroke(q.path, SHADE, q.width) }
            c.restore()
        }
        parts.forEach { q ->
            if (q.width == 0f) {
                // 线条风：色块和线框错开一点
                c.save(); if (style == "line") c.translate(1.6f, 1.6f)
                fill.color = q.color; c.drawPath(q.path, fill); if (style == "cream") stroke(q.path, q.color, .8f)
                c.restore()
                if (ow > 0) stroke(q.path, ink, ow)
            } else {
                // 清单上的细线在像素风里描了边会糊成一团
                if (ow > 0 && style != "line" && !(style == "pixel" && name == "todo")) stroke(q.path, ink, q.width + ow * 1.6f)
                stroke(q.path, q.color, q.width)
            }
        }
        c.restore()
    }

    /** 一格扇片：两条直边各让出 g，缝隙从里到外一样宽 */
    private fun wedge(r0: Float, r1: Float, a0: Float, a1: Float, g: Float): Path {
        fun d(r: Float) = Math.toDegrees(asin(min(1f, g / r).toDouble())).toFloat()
        val p = Path()
        p.arcTo(RectF(-r1, -r1, r1, r1), a0 + d(r1), a1 - a0 - 2 * d(r1), true)
        p.arcTo(RectF(-r0, -r0, r0, r0), a1 - d(r0), -(a1 - a0 - 2 * d(r0)), false)
        p.close()
        return p
    }

    private val SHADE = 0xFF8A5530.toInt()
    private val LOOKS = mapOf(
        "cream" to look("EBC592 E2C197 FFFDF7 FFF3DF 4A3340 F0A05C B96C33 FFFFFF", 7f),
        "comic" to look("FFD95A 3B2A2A FFFFFF FFF3CF 3B2A2A F58E5B 3B2A2A FFFFFF", 5f),
        "line" to look("FBF7F0 4A4046 FFFFFF FFF3E8 3A3633 F6B98C 4A4046 3A3633", 4f),
        "pixel" to look("8A5732 4A2F20 F6E3BF EFD6AA 4A2F20 F4BD42 A9702A 4A2F20", 0f),
    )
    /** 图的半边长：底盘加上暗边、投影 */
    private val REACH = WheelLayout.RB + 7
    private fun look(s: String, round: Float) = s.split(' ').map { (0xFF000000 or it.toLong(16)).toInt() }
        .let { Look(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7], round) }

    /** 图标：32×32 的矢量；width > 0 是线，否则是色块 */
    private val ICONS: Map<String, List<F>> by lazy { mapOf(
        "more" to listOf(F("M7 12.8a4.2 4.2 0 1 0 .01 0Z", 0xFFF29BAE.toInt()), F("M16 12.8a4.2 4.2 0 1 0 .01 0Z", 0xFFF4C046.toInt()), F("M25 12.8a4.2 4.2 0 1 0 .01 0Z", 0xFF6FB4E8.toInt())),
        "feed" to listOf(F("M9 13a4 4 0 1 0 .01 0ZM16 9a4.500 4.500 0 1 0 .01 0ZM23 13a4 4 0 1 0 .01 0Z", 0xFFC98B52.toInt()),
            F("M3 17h26l-3.500 10a2.500 2.500 0 0 1-2.400 1.700H8.900a2.500 2.500 0 0 1-2.400-1.700Z", 0xFFE77A86.toInt()),
            F("M16 20.500l1.800 1.300a1.700 1.700 0 0 1-1.800 3.200 1.700 1.700 0 0 1-1.800-3.200Z", 0xFFFFF6E6.toInt())),
        "drink" to listOf(F("M16 2.500c5 6.500 9 11 9 16.500a9 9 0 0 1-18 0C7 13.500 11 9 16 2.500Z", 0xFF6FB4E8.toInt()),
            F("M11.500 19a4.800 4.800 0 0 0 3.500 4.800", 0xFFFFF6E6.toInt(), 2.2f)),
        "combo" to listOf(F("M3 25c5 1 9-1 12-6", 0xFF8FC7E8.toInt(), 3.0f),
            F("M4 18c4 0 6-2 8-5", 0xFF8FC7E8.toInt(), 3.0f),
            F("M21.0 2.5L23.8 8.2L30.0 9.1L25.5 13.5L26.6 19.7L21.0 16.8L15.4 19.7L16.5 13.5L12.0 9.1L18.2 8.2Z", 0xFFF7C548.toInt()),
            F("M9.5 3.8L10.7 6.3L13.5 6.7L11.5 8.6L12.0 11.4L9.5 10.1L7.0 11.4L7.5 8.6L5.5 6.7L8.3 6.3Z", 0xFFF0955A.toInt())),
        "roll" to listOf(F("M16 8a10 10 0 1 0 .01 0Z", 0xFFE77A86.toInt()),
            F("M9 13c5-1 10 2 13 9M8 19c4-1 8 1 10 7M14 9c5 0 9 3 11 8", 0xFFFFF6E6.toInt(), 1.8f),
            F("M4 9c3-5 9-7 14-6", 0xFF8FC7E8.toInt(), 2.6f),
            F("M17 -.5l6.5 3.6-6 4Z", 0xFF8FC7E8.toInt())),
        "spin" to listOf(F("M26 13A10.5 10.5 0 0 0 7 11", 0xFF6CC3A0.toInt(), 3.4f),
            F("M6 19a10.5 10.5 0 0 0 19 2", 0xFFF0955A.toInt(), 3.4f),
            F("M2.5 11.5l9.5 1.5-6-8Z", 0xFF6CC3A0.toInt()),
            F("M29.5 20.5L20 19l6 8Z", 0xFFF0955A.toInt())),
        "bow" to listOf(F("M9 28c-3-6-3-12 1-17 2-2 5-1 5 2l1 15Z", 0xFFF9D3B8.toInt()),
            F("M23 28c3-6 3-12-1-17-2-2-5-1-5 2l-1 15Z", 0xFFF1BC9B.toInt()),
            F("M7 24h18v5a1 1 0 0 1-1 1H8a1 1 0 0 1-1-1Z", 0xFFE77A86.toInt()),
            F("M16 23a3.4 3.4 0 1 0 .01 0Z", 0xFFF7C548.toInt()),
            F("M10 6L8 3M16 5V1.5M22 6l2-3", 0xFFF7C548.toInt(), 2.2f)),
        "easter" to listOf(F("M16 3c6 0 10 9 10 15a10 10.500 0 0 1-20 0C6 12 10 3 16 3Z", 0xFFFFF6E6.toInt()),
            F("M6.3 15.500l3.900 3 3.900-3.500 3.900 3.500 3.900-3.500 3.800 3c.4 1.600.4 3.200 0 5H6.300c-.5-2.500-.4-5 0-7.500Z", 0xFFF3A6B8.toInt()),
            F("M12 8.500a1.700 1.700 0 1 0 .01 0ZM19.500 9.500a1.700 1.700 0 1 0 .01 0Z", 0xFFF7C548.toInt())),
        "todo" to listOf(F("M6 5h20a2 2 0 0 1 2 2v20a2 2 0 0 1-2 2H6a2 2 0 0 1-2-2V7a2 2 0 0 1 2-2Z", 0xFF8DB7E6.toInt()),
            F("M7.5 8.5h17v17.5h-17Z", 0xFFFFF6E6.toInt()), F("M11 2.5h10v5H11Z", 0xFFF0955A.toInt()),
            F("M9.5 13.5l1.6 1.6 2.8-3.2M9.5 20.5l1.6 1.6 2.8-3.2", 0xFF6CC3A0.toInt(), 2.2f),
            F("M17.5 14H22M17.5 21H22", 0xFFF0955A.toInt(), 2.2f)),
        "act" to listOf(F("M16 15c5 0 9 5 9 9 0 3-2.5 4.5-5 4-2-.4-3-.6-4-.6s-2 .2-4 .6c-2.5.5-5-1-5-4 0-4 4-9 9-9Z", 0xFFF3A6B8.toInt()),
            F("M6 11.5a2.8 3.6 0 1 0 .01 0ZM12 4.5a3 3.9 0 1 0 .01 0ZM20 4.5a3 3.9 0 1 0 .01 0ZM26 11.5a2.8 3.6 0 1 0 .01 0Z", 0xFFF3A6B8.toInt())),
        "back" to listOf(F("M12 6L4 13l8 7M5 13h14a8 7 0 0 1 0 14h-5", 0xFFF0955A.toInt(), 3.4f)),
        "sleep" to listOf(F("M19 4A12 12 0 1 0 28 21 10.500 10.500 0 0 1 19 4Z", 0xFFF7C548.toInt()),
            F("M21 5h6l-6 7h6", 0xFF9A8AD6.toInt(), 2.4f)),
        "hide" to listOf(F("M6 21V6l6 5h8l6-5v15Z", 0xFFF9D3B8.toInt()),
            F("M11 15.500a1.700 2 0 1 0 .01 0ZM21 15.500a1.700 2 0 1 0 .01 0Z", 0xFF4A3340.toInt()),
            F("M2 20h28v7a2 2 0 0 1-2 2H4a2 2 0 0 1-2-2Z", 0xFF8DB7E6.toInt()),
            F("M7 17.500h5v4a2.500 2.500 0 0 1-5 0ZM20 17.500h5v4a2.500 2.500 0 0 1-5 0Z", 0xFFF1BC9B.toInt())),
        "away" to listOf(F("M5 14h22v14a1.500 1.500 0 0 1-1.500 1.500h-19A1.500 1.500 0 0 1 5 28Z", 0xFFFFF6E6.toInt()),
            F("M16 2.500L31 15.500H1Z", 0xFFE77A86.toInt()),
            F("M12 29.500V22a4 4 0 0 1 8 0v7.500Z", 0xFF9A6A4B.toInt())),
    ) }
}
