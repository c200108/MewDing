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
import kotlin.math.atan2
import kotlin.math.cos
import kotlin.math.hypot
import kotlin.math.min
import kotlin.math.sin

/**
 * 桌面宠物长按转盘里有什么。要加减、换顺序、改名字，只改这一处；格子宽窄自动平分。
 * 一格要装更多内容：在 [PAGES] 里加一层，键就是那一格的 key，点它就展开；里圈放一个 [BACK] 用来返回。
 */
object WheelMenu {
    /** lock 不为空 = 还没学会：图标变淡、加小锁，下面写条件。more = 点了展开下一层 */
    data class Item(val key: String, val label: String, val lock: String? = null, val more: Boolean = false)
    /** 一层转盘。outer 从上到下（朝上、朝下开时从左到右） */
    class Page(val outer: List<String>, val inner: List<String>, val parent: String? = null)

    const val ROOT = ""
    const val BACK = "back"
    val PAGES = mapOf(
        ROOT to Page(listOf("feed", "drink", "todo", "act"), listOf("hide", "sleep", "away")),
        "act" to Page(listOf("roll", "combo", "spin", "bow", "easter"), listOf(BACK), ROOT),
    )
    /** 要学会才能用的动作，对应 Catalog.unlocks 里的等级 */
    private val LEVEL = mapOf("roll" to 0, "spin" to 1, "bow" to 2, "easter" to 3)

    private fun label(key: String, sleeping: Boolean) = when (key) {
        "feed" -> tr("喂食"); "drink" -> tr("饮水"); "roll" -> tr("打滚"); "combo" -> tr("连招"); "spin" -> tr("转圈")
        "bow" -> tr("作揖"); "easter" -> tr("彩蛋"); "todo" -> tr("待办"); "act" -> tr("动作"); BACK -> tr("返回"); "hide" -> tr("躲起来"); "away" -> tr("收起")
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
            Item(k, label(k, pet?.sleeping == true), lock, k != ROOT && k in PAGES)
        }
    }
}

/**
 * 转盘的几何（纯计算，单位 dp）：靠哪条边就朝屏幕里开半个，两头各多展开一点；在屏幕中间是一整圈。
 * 离角落太近时沿着边挪，窄屏、横屏等比缩小，保证每一格都在屏幕里。
 */
object WheelLayout {
    /** 里圈只有「返回」时窄一点，外圈的格子就能宽一点 */
    const val THIN1 = 85f; const val WIDE0 = 92f
    const val HUB = 42f; const val I0 = 49f; const val I1 = 101f; const val O0 = 108f; const val O1 = 164f; const val BASE = 171f
    /** 底盘外面还有花边和暗边 */
    const val EDGE = 6f
    /** 半圈两头各多展开的角度：外圈、内圈 */
    private const val EX_OUT = 11f; private const val EX_IN = 15f
    /** 宠物中心离最近的边超过这么远，就当它在屏幕中间 */
    const val MIDDLE = 100f
    private const val SIDE_FIRST = 24f

    data class Insets(val left: Float = 0f, val top: Float = 0f, val right: Float = 0f, val bottom: Float = 0f)
    /** a0、a1 是角度（0 右、90 下），r0、r1 是内外半径，都是没缩放的 */
    data class Sector(val outer: Boolean, val index: Int, val a0: Float, val a1: Float, val r0: Float, val r1: Float) {
        val mid get() = (a0 + a1) / 2
        val r get() = (r0 + r1) / 2
    }
    data class Wheel(val cx: Float, val cy: Float, val face: Int, val full: Boolean, val scale: Float, val base: Float, val sectors: List<Sector>) {
        /** 点在哪一格上；中间的宠物、缝隙和外面都是 -1 */
        fun hit(x: Float, y: Float): Int {
            val dx = (x - cx) / scale; val dy = (y - cy) / scale; val d = hypot(dx, dy)
            val a = Math.toDegrees(atan2(dy.toDouble(), dx.toDouble())).toFloat()
            return sectors.indexOfFirst { s -> d in s.r0 - 3.5f..s.r1 + 3.5f && generateSequence(a - 720) { it + 360 }.take(5).any { it >= s.a0 && it < s.a1 } }
        }
        fun center(i: Int): Pair<Float, Float> = sectors[i].let { s ->
            val t = Math.toRadians(s.mid.toDouble()); cx + s.r * scale * cos(t).toFloat() to cy + s.r * scale * sin(t).toFloat()
        }
    }

    /** px、py：宠物中心；w、h：屏幕；ins：状态栏、挖孔、手势条要让开多少。sectors 先外圈后内圈。sub = 展开的下一层（里圈是「返回」） */
    fun place(px: Float, py: Float, w: Float, h: Float, outer: Int, inner: Int, ins: Insets = Insets(), sub: Boolean = false): Wheel {
        // 4 个以内只用一圈，放在里面那圈的位置（宽一点）；下一层和第一层一样大，展开时盘不会忽大忽小
        val single = !sub && outer + inner <= 4
        val base = if (single) I0 + 72f else BASE
        val need = base + EDGE
        val l = ins.left; val t = ins.top; val r = w - ins.right; val b = h - ins.bottom
        // 角落里两条边差不多近时算左右边：宠物平时就贴着左右，沿着边上下挪一点就好
        val d = listOf(px - l to 0, r - px to 180, py - t + SIDE_FIRST to 90, b - py + SIDE_FIRST to -90).minBy { it.first }
        val full = d.first > MIDDLE
        val face = if (full) -90 else d.second
        val sideways = !full && (face == 0 || face == 180)
        // 离边多远放圆心：左右两边把宠物露全就行，上下两边要让开状态栏和手势条
        val off = if (sideways) 38f else 46f
        val room = when { full -> min(r - l, b - t) / 2 / need; sideways -> min((b - t) / 2 / need, (r - l) / (need + off)); else -> min((r - l) / 2 / need, (b - t) / (need + off)) }
        val k = min(1f, room)
        val half = need * k
        fun fit(v: Float, lo: Float, hi: Float) = if (hi < lo) (lo + hi) / 2 else v.coerceIn(lo, hi)
        val cx = when { sideways && face == 0 -> l + off * k; sideways -> r - off * k; else -> fit(px, l + half, r - half) }
        val cy = when { !full && face == 90 -> t + off * k; !full && face == -90 -> b - off * k; else -> fit(py, t + half, b - half) }
        val out = ArrayList<Sector>()
        fun ring(n: Int, isOuter: Boolean, r0: Float, r1: Float, ex: Float) {
            if (n == 0) return
            val step = if (full) 360f / n else (180 + 2 * ex) / n
            val from = face - if (full) 180f else 90 + ex
            for (i in 0 until n) {
                // 朝左、朝下开时角度反着走，第一项总在上面 / 左边
                val j = if (!full && (face == 180 || face == 90)) n - 1 - i else i
                out += Sector(isOuter, i, from + j * step, from + (j + 1) * step, r0, r1)
            }
        }
        if (single) ring(outer + inner, true, I0, I0 + 65, EX_IN) else {
            ring(outer, true, if (sub) WIDE0 else O0, O1, EX_OUT); ring(inner, false, I0, if (sub) THIN1 else I1, EX_IN)
        }
        return Wheel(cx, cy, face, full, k, base, out)
    }

    /** 开着转盘时那句提示（bw × bh）放哪，返回左上角：先放转盘上面，放不下放下面，横屏放旁边，总之不和转盘叠在一起 */
    fun tip(q: Wheel, bw: Float, bh: Float, w: Float, h: Float, ins: Insets = Insets()): Pair<Float, Float> {
        val far = (q.base + EDGE) * q.scale + 10
        val l = ins.left + 8; val t = ins.top + 8; val r = w - ins.right - 8 - bw; val b = h - ins.bottom - 8 - bh
        fun into(v: Float, lo: Float, hi: Float) = if (hi < lo) lo else v.coerceIn(lo, hi)
        val x = into(q.cx - bw / 2, l, r); val y = into(q.cy - bh / 2, t, b)
        val up = q.cy - far - bh; val down = q.cy + far; val left = q.cx - far - bw; val right = q.cx + far
        return when { up >= t -> x to up; down <= b -> x to down; left >= l -> left to y; right <= r -> right to y; else -> x to t }
    }
}

/** 转盘怎么画：四种界面风格各一套颜色和边框，照定稿图来。整个盘先画成一张图，选中变了才重画 */
class WheelArt(ctx: Context, private val density: Float) {
    private class Look(val plate: Int, val plateDark: Int, val out: Int, val out2: Int, val inn: Int, val lip: Int, val ink: Int, val on: Int, val onLip: Int, val onInk: Int, val hub: Int, val round: Float)
    private class F(d: String, val color: Int, val width: Float = 0f) { val path: Path = PathParser.createPathFromPathData(d)!! }

    private var bmp: Bitmap? = null
    private var key: Any? = null
    private val text = Paint(Paint.ANTI_ALIAS_FLAG).apply { textAlign = Paint.Align.CENTER }
    private val blit = Paint()

    /** 四周留的边（花边、暗边、投影都在里面） */
    private fun reach(w: WheelLayout.Wheel) = w.base + 11

    fun recycle() { bmp = null; key = null }

    /** 在 canvas（像素）上画整个盘和字；宠物由外面画在圆心 */
    fun draw(canvas: Canvas, w: WheelLayout.Wheel, items: List<WheelMenu.Item>, style: String, sel: Int, face: Typeface?) {
        val look = LOOKS[style] ?: LOOKS.getValue("line")
        val pixel = style == "pixel"
        val k = density * w.scale
        // 像素风：按 1.5dp 一个点画小图，再不插值放大
        val unit = if (pixel) 1 / 1.5f else k
        val id = listOf(w, items, style, sel)
        val r = reach(w)
        if (id != key || bmp == null) {
            val n = kotlin.math.ceil(r * 2 * unit).toInt().coerceAtLeast(1)
            val b = bmp?.takeIf { it.width == n }?.also { it.eraseColor(0) } ?: Bitmap.createBitmap(n, n, Bitmap.Config.ARGB_8888)
            val c = Canvas(b); c.scale(unit, unit); c.translate(r, r)
            paint(c, w, items, style, look, sel)
            bmp = b; key = id
        }
        val px = w.cx * density; val py = w.cy * density
        blit.isFilterBitmap = !pixel
        canvas.drawBitmap(bmp!!, null, RectF(px - r * k, py - r * k, px + r * k, py + r * k), blit)
        // 字单独画，像素风也保持清楚
        text.typeface = Typeface.create(face ?: Typeface.DEFAULT, if (style == "line") Typeface.NORMAL else Typeface.BOLD)
        w.sectors.forEachIndexed { i, s ->
            val it = items[i]; val on = i == sel && it.lock == null
            val (x, y) = pos(s, on)
            val label = it.lock ?: if (it.more) it.label + " ›" else it.label
            text.color = if (on) look.onInk else if (it.lock != null) look.ink and 0xFFFFFF or (0x8C shl 24) else look.ink
            text.textSize = 13f * k
            val max = (if (s.outer && s.r0 > 100) 50f else 58f) * k
            text.measureText(label).let { m -> if (m > max) text.textSize = (13f * max / m).coerceAtLeast(8f) * k }
            canvas.drawText(label, px + x * k, py + (y + fit(s, w).down + if (on) 2 else 0) * k, text)
        }
    }

    /** 图标多大、往上让多少、字往下放多少：格子宽就大一点 */
    private class Fit(val size: Float, val up: Float, val down: Float)
    private val fits = listOf(Fit(27f, 8f, 17f), Fit(29f, 10f, 19f), Fit(32f, 9.5f, 21f), Fit(24f, 8f, 17f), Fit(16f, 6.5f, 14f))
    private fun fit(s: WheelLayout.Sector, w: WheelLayout.Wheel) = fits[when {
        s.outer && s.r0 == WheelLayout.WIDE0 -> 2
        s.outer -> if (w.sectors.count { it.outer } <= 4 && s.r0 > 100) 1 else 0
        s.r1 == WheelLayout.THIN1 -> 4
        else -> 3
    }]

    private fun pos(s: WheelLayout.Sector, on: Boolean): Pair<Float, Float> {
        val a = Math.toRadians(s.mid.toDouble()); val r = s.r + if (on) 2f else 0f
        return r * cos(a).toFloat() to r * sin(a).toFloat()
    }

    private val fill = Paint(); private val line = Paint().apply { this.style = Paint.Style.STROKE }

    private fun Canvas.disc(r: Float, color: Int, x: Float = 0f, y: Float = 0f) { fill.color = color; drawCircle(x, y, r, fill) }
    private fun Canvas.ring(r: Float, color: Int, w: Float) { line.color = color; line.strokeWidth = w; drawCircle(0f, 0f, r, line) }

    private fun paint(c: Canvas, w: WheelLayout.Wheel, items: List<WheelMenu.Item>, style: String, t: Look, sel: Int) {
        val aa = style != "pixel"
        fill.isAntiAlias = aa; line.isAntiAlias = aa; line.pathEffect = null
        val base = w.base
        when (style) {
            "cream" -> {
                val lace = scallop(base)
                c.save(); c.translate(0f, 5f); fill.color = t.plateDark; c.drawPath(lace, fill); c.restore()
                fill.color = t.plate; c.drawPath(lace, fill)
                line.pathEffect = DashPathEffect(floatArrayOf(1f, 9f), 0f); line.strokeCap = Paint.Cap.ROUND
                c.ring(base - 1, 0xFFF6DDB6.toInt(), 2f); line.pathEffect = null
            }
            "comic" -> {
                c.disc(base + 3, t.plateDark, 4f, 5f); c.disc(base + 2, t.plate); c.ring(base + 2, t.plateDark, 3f)
                fill.color = 0xFFF2B632.toInt()
                val n = (base / 7).toInt() + 1
                for (i in -n..n) for (j in -n..n) { val x = i * 7f; val y = j * 7f; if (hypot(x, y) < base - 1) c.drawCircle(x, y, 1.1f, fill) }
            }
            "line" -> { c.disc(base, 0xFFF6C9A6.toInt(), 5f, 5f); c.disc(base, t.plate); c.ring(base, t.plateDark, 1.3f) }
            else -> { c.disc(base + 4, t.plateDark); c.disc(base + 1, t.plate); c.ring(base - 1, 0xFFB97F4E.toInt(), 2f) }
        }
        w.sectors.forEachIndexed { i, s ->
            val on = i == sel && items[i].lock == null
            val a = Math.toRadians(s.mid.toDouble()); val pop = if (on) 2f else 0f
            c.save(); c.translate(pop * cos(a).toFloat(), pop * sin(a).toFloat())
            val rr = t.round
            val d = wedge(s.r0 + rr, s.r1 - rr, s.a0, s.a1, 2.6f + rr)
            val f = if (on) t.on else if (s.outer) (if (s.index % 2 == 1) t.out2 else t.out) else t.inn
            val e = if (on) t.onLip else t.lip
            line.strokeJoin = Paint.Join.ROUND
            fun slab(color: Int, extra: Float = 0f) { fill.color = color; c.drawPath(d, fill); line.color = color; line.strokeWidth = 2 * rr + extra; c.drawPath(d, line) }
            when (style) {
                "cream" -> { c.save(); c.translate(0f, 3.5f); slab(e); c.restore(); slab(f) }
                "pixel" -> {
                    fill.color = e; c.drawPath(d, fill); line.strokeJoin = Paint.Join.MITER; line.color = t.plateDark; line.strokeWidth = 3f; c.drawPath(d, line)
                    fill.color = f; c.drawPath(wedge(s.r0 + 4, s.r1 - 4, s.a0, s.a1, 6f), fill)
                }
                else -> {
                    if (style == "line" && on) { c.save(); c.translate(3f, 3f); slab(0xFFF0A97A.toInt()); c.restore() }
                    slab(e, if (style == "comic") 4.4f else 2.4f); slab(f)
                }
            }
            c.restore()
            val (x, y) = pos(s, on); val t0 = fit(s, w); val size = t0.size; val up = t0.up
            if (on) c.disc(size / 2 + 1.5f, 0xFFFFF8EA.toInt(), x, y - up - 1)
            val locked = items[i].lock != null
            if (locked) c.saveLayerAlpha(x - 26, y - 36, x + 26, y + 16, 0x66)
            icon(c, items[i].key, x, y - up - if (on) 1 else 0, size - if (on) 5 else 0, style)
            if (locked) { c.restore(); lock(c, x + size * .42f, y - up + size * .3f, t) }
        }
        when (style) {
            "cream" -> { c.disc(WheelLayout.HUB, 0xFFD9A970.toInt(), 0f, 3f); c.disc(WheelLayout.HUB, t.hub) }
            "pixel" -> { c.disc(WheelLayout.HUB, t.plateDark); c.disc(WheelLayout.HUB - 3, t.hub) }
            else -> { c.disc(WheelLayout.HUB, t.hub); c.ring(WheelLayout.HUB, t.plateDark, if (style == "comic") 3f else 1.3f) }
        }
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

    private fun scallop(base: Float): Path {
        val n = 44; val p = Path()
        for (i in 0 until n * 12) {
            val a = Math.toRadians(i / (n * 12.0) * 360)
            val r = base + 4 * abs(sin(a * n / 2)).toFloat()
            val x = r * cos(a).toFloat(); val y = r * sin(a).toFloat()
            if (i == 0) p.moveTo(x, y) else p.lineTo(x, y)
        }
        p.close()
        return p
    }

    private val SHADE = 0xFF8A5530.toInt()
    private val LOOKS = mapOf(
        "cream" to look("EBC592 C99A62 FFFDF7 FFF6E6 FFE9CC E2C197 4A3340 F0A05C B96C33 FFFFFF FFF3DD", 8f),
        "comic" to look("FFD95A 3B2A2A FFFFFF FFF7E0 BFEBDD 3B2A2A 3B2A2A F58E5B 3B2A2A FFFFFF FFFFFF", 6f),
        "line" to look("FBF7F0 4A4046 FFFFFF FFFFFF FFF3E8 4A4046 3A3633 F6B98C 4A4046 3A3633 FFFFFF", 5f),
        "pixel" to look("8A5732 4A2F20 F6E3BF EFD6AA DDEBC6 C08A5B 4A2F20 F4BD42 A9702A 4A2F20 F9ECD2", 0f),
    )
    private fun look(s: String, round: Float) = s.split(' ').map { (0xFF000000 or it.toLong(16)).toInt() }
        .let { Look(it[0], it[1], it[2], it[3], it[4], it[5], it[6], it[7], it[8], it[9], it[10], round) }

    /** 图标：32×32 的矢量；width > 0 是线，否则是色块 */
    private val ICONS: Map<String, List<F>> by lazy { mapOf(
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
