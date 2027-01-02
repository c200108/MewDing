package com.mengding.app.logic

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.float
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.zip.Inflater
import kotlin.math.ceil
import kotlin.math.floor
import kotlin.math.hypot
import kotlin.math.roundToInt

/**
 * 世界地图导航（1.4.3）：实景坐标（米）和地图格子互换、寻路。纯计算，单测覆盖；数据在 assets/hd2d/nav.bin（tools/pixelworld/nav/navworld.py 从场景包里算出来）。
 * 路线顺着路走：路面便宜，草地贵。室外连成一整片，是同一张图（world）；数据里要是有分开的几张图，就走它们之间的光圈。
 */
class MapNav(val maps: List<Area>) {
    /** 一张大地图：能走的格子（0 = 走不到，其余是代价 × 60；第一行在最南边）、去别处的门和光圈、地图上有名字的地方 */
    class Area(val id: String, val area: String, val x0: Float, val y0: Float, val g: Float, val nx: Int, val ny: Int, private val m: FloatArray,
               private val s: FloatArray, private val r: FloatArray, val doors: Map<String, P>, val gates: List<Gate>, val dest: List<Goal>, val cost: ByteArray, private val soft: Float = 0f, private val parts: List<Part> = emptyList()) {
        /** 实景 → 地图格子：整体的对应，加上附近几个对准过的地方拉一把 */
        fun toMap(x: Float, y: Float): P {
            var a = 0.0; var b = 0.0; var sum = 0.0
            for (i in s.indices step 2) {
                val dx = (x - s[i]).toDouble(); val dy = (y - s[i + 1]).toDouble(); val k = dx * dx + dy * dy
                val w = if (soft > 0) kotlin.math.exp(-k / 2 / soft / soft) else 1 / ((k + 4) * (k + 4))
                a += w * r[i]; b += w * r[i + 1]; sum += w
            }
            if (soft > 0) sum += .35
            return P(x * m[0] + y * m[2] + m[4] + (a / sum).toFloat(), x * m[1] + y * m[3] + m[5] + (b / sum).toFloat())
        }

        /** 头像小标和路线画在哪：和 toMap 一样，只是走到有名字的地方跟前时挪到它的图案那里（有几栋房子，地图上画的位置和实景差一截） */
        fun pin(x: Float, y: Float): P {
            val q = toMap(x, y); val d = dest.minByOrNull { hypot(it.at.x - x, it.at.y - y) } ?: return q
            val t = 1 - hypot(d.at.x - x, d.at.y - y) / 8; if (t <= 0) return q
            val k = t * t * (3 - 2 * t); val o = toMap(d.at.x, d.at.y); return P(q.x + (d.u - o.x) * k, q.y + (d.v - o.y) * k)
        }
        /** 地图格子 → 实景（toMap 反过来，走几步逼近）。只给照着地图搭的大场景用：珊瑚港、金沙原的实景和地图长得不一样 */
        fun fromMap(u: Float, v: Float): P {
            val det = m[0] * m[3] - m[1] * m[2]; var p = P(0f, 0f); var du = 0f; var dv = 0f
            for (k in 0 until 14) {
                val a = u - du - m[4]; val b = v - dv - m[5]
                p = P((a * m[3] - b * m[2]) / det, (b * m[0] - a * m[1]) / det)
                val q = toMap(p.x, p.y); du = q.x - (p.x * m[0] + p.y * m[2] + m[4]); dv = q.y - (p.x * m[1] + p.y * m[3] + m[5])
            }
            return p
        }
        /** 地图上点的这一处离哪个能走的格子最近，附近没有就是 -1 */
        fun under(u: Float, v: Float): Int = fromMap(u, v).let { snap(it.x, it.y, 2.5f) }
        fun has(place: String) = parts.any { it.id == place }
        /** 这一处算哪个地方（场景编号，见 Places） */
        fun place(x: Float, y: Float): String = parts.minByOrNull { it.far(x, y) }?.id ?: id

        fun cell(x: Float, y: Float): Int {
            val i = floor((x - x0) / g).toInt(); val j = floor((y - y0) / g).toInt()
            return if (i < 0 || j < 0 || i >= nx || j >= ny) -1 else j * nx + i
        }
        fun center(c: Int) = P(x0 + (c % nx + .5f) * g, y0 + (c / nx + .5f) * g)
        fun open(c: Int) = c >= 0 && cost[c].toInt() != 0

        /** 离这里最近的能走的格子，reach 米以内没有就是 -1 */
        fun snap(x: Float, y: Float, reach: Float = 18f): Int {
            val c0 = cell(x, y); if (open(c0)) return c0
            val i0 = floor((x - x0) / g).toInt(); val j0 = floor((y - y0) / g).toInt(); val n = ceil(reach / g).toInt()
            var best = -1; var bd = n * n + 1
            for (j in maxOf(0, j0 - n)..minOf(ny - 1, j0 + n)) for (i in maxOf(0, i0 - n)..minOf(nx - 1, i0 + n)) {
                val d = (i - i0) * (i - i0) + (j - j0) * (j - j0)
                if (d < bd && cost[j * nx + i].toInt() != 0) { bd = d; best = j * nx + i }
            }
            return best
        }

        /** 从 a 走到 b（A*，八个方向）。走不到是 null */
        fun route(a: P, b: P): Path? {
            val s = snap(a.x, a.y); val e = snap(b.x, b.y); if (s < 0 || e < 0) return null
            val n = nx * ny; val far = FloatArray(n) { Float.MAX_VALUE }; val from = IntArray(n) { -1 }; val done = BooleanArray(n)
            val heap = Heap(); val ex = e % nx; val ey = e / nx
            far[s] = 0f; heap.push(0f, s)
            while (heap.size > 0) {
                val q = heap.pop(); if (q == e) break
                if (done[q]) continue
                done[q] = true; val qx = q % nx; val qy = q / nx; val cq = cost[q].toInt() and 255
                for (dy in -1..1) for (dx in -1..1) {
                    if (dx == 0 && dy == 0) continue
                    val x = qx + dx; val y = qy + dy; if (x < 0 || y < 0 || x >= nx || y >= ny) continue
                    val c = y * nx + x; val cc = cost[c].toInt() and 255; if (cc == 0 || done[c]) continue
                    if (dx != 0 && dy != 0 && (cost[qy * nx + x].toInt() == 0 || cost[y * nx + qx].toInt() == 0)) continue      // 不从墙角斜着挤过去
                    val v = far[q] + (if (dx != 0 && dy != 0) 1.4142f else 1f) * (cq + cc) / 120f
                    if (v < far[c]) { far[c] = v; from[c] = q; heap.push(v + hypot((x - ex).toFloat(), (y - ey).toFloat()) * .4f, c) }
                }
            }
            if (from[e] < 0 && e != s) return null
            val cells = ArrayList<Int>(); var q = e; while (q >= 0) { cells += q; q = from[q] }; cells.reverse()
            // 走成顺滑的线；抹平以后落到墙里的点还用原来的
            val raw = cells.map(::center)
            val line = raw.indices.map { i ->
                if (i == 0 || i == raw.size - 1) return@map raw[i]
                val k = minOf(4, i, raw.size - 1 - i); var x = 0f; var y = 0f
                for (t in i - k..i + k) { x += raw[t].x; y += raw[t].y }
                P(x / (2 * k + 1), y / (2 * k + 1)).takeIf { open(cell(it.x, it.y)) } ?: raw[i]
            }
            return Path(line, far[e] * g)
        }
    }

    /** 去别的大地图的光圈：to = 场景里这个光圈写的去处，map = 到了哪张图，out = 出来站在那张图的哪儿 */
    class Gate(val to: String, val at: P, val map: String, val out: P)
    /** 大场景里的一块（西、东、南、北）属于哪个地方 */
    class Part(val id: String, private val b: FloatArray) { fun far(x: Float, y: Float) = hypot(maxOf(b[0] - x, 0f, x - b[1]), maxOf(b[2] - y, 0f, y - b[3])) }
    data class P(val x: Float, val y: Float) { fun to(o: P) = hypot(o.x - x, o.y - y) }
    /** cost：算上路好不好走的长短，只用来比较 */
    class Path(val pts: List<P>, val cost: Float) { val len = (1 until pts.size).sumOf { pts[it - 1].to(pts[it]).toDouble() }.toFloat() }
    /** 要去的地方。map = 在哪张大地图，at = 实景里停在哪，u、v = 地图上旗子插在哪，room = 门口是哪间屋子（没有就空着）；name 空着 = 随手点的一处；area = 地图上的哪个分区，place = 场景编号 */
    data class Goal(val map: String, val name: String, val at: P, val u: Float, val v: Float, val room: String = "", val area: String = "", val place: String = map)
    /** 一张图里的一段：gate = 走到哪个光圈里去下一张图，空 = 终点就在这张图 */
    class Leg(val map: String, val gate: String, val path: Path)
    /** 画在地图上的一个点：d = 从起点走到这里多少米，hop = 从上一点到这里是过光圈 */
    class Dot(val u: Float, val v: Float, val d: Float, val hop: Boolean)
    class Plan(val legs: List<Leg>, val line: List<Dot>) {
        val len = legs.sumOf { it.path.len.toDouble() }.toFloat()
        val hops get() = legs.size - 1
    }

    /** 场景编号在哪张图里：连成一整片的那些地方都是 world */
    fun area(id: String): Area? = maps.firstOrNull { it.id == id || it.has(id) }
    /** 宠物在屋子里：地图上算在屋子门口 */
    fun door(room: String): Pair<Area, P>? = maps.firstNotNullOfOrNull { a -> a.doors[room]?.let { a to P(it.x, it.y - 1.3f) } }
    /** 在哪儿 → 大地图和坐标；屋子里换成门口。不认识的地方是 null */
    fun spot(scene: String, x: Float, y: Float): Pair<Area, P>? = area(scene)?.let { it to P(x, y) } ?: door(scene)

    fun goal(area: String, name: String): Goal? = maps.firstNotNullOfOrNull { m -> m.dest.firstOrNull { it.area == area && it.name == name } }

    /** 地图上随手点了一处（珊瑚港、金沙原的实景和地图对不上，不算）：能走到的地方，或者 null */
    fun tapped(u: Float, v: Float): Goal? {
        val a = area(Places.TOWN) ?: return null
        val c = a.under(u, v); if (c < 0) return null
        val at = a.center(c); val m = a.toMap(at.x, at.y)
        return Goal(a.id, "", at, m.x, m.y, place = a.place(at.x, at.y))
    }

    private val between = HashMap<String, Path?>()
    /** 从现在的地方到目的地：几张图之间走哪几个光圈都试一遍，挑最短的 */
    @Synchronized fun plan(map: String, from: P, to: Goal): Plan? {
        val start = area(map) ?: return null; val end = area(to.map) ?: return null
        var best: List<Leg>? = null; var bestCost = Float.MAX_VALUE
        fun go(a: Area, came: Gate?, legs: List<Leg>, sum: Float, seen: Set<String>) {
            // 从光圈出来就站在对面光圈旁边；两头都是光圈的那一段记下来，不用每次重算
            val p = came?.out ?: from
            if (a === end) a.route(p, to.at)?.let { if (sum + it.cost < bestCost) { bestCost = sum + it.cost; best = legs + Leg(a.id, "", it) } }
            if (a === end && came == null && best != null) return          // 本来就在这张图、走得到：不出去绕
            for ((i, g) in a.gates.withIndex()) {
                if (g.map in seen) continue
                val b = area(g.map) ?: continue
                val way = if (came == null) a.route(p, g.at) else between.getOrPut("${came.map}@${came.out}>$i") { a.route(p, g.at) }
                if (way != null && sum + way.cost + HOP < bestCost) go(b, g, legs + Leg(a.id, g.to, way), sum + way.cost + HOP, seen + b.id)
            }
        }
        go(start, null, emptyList(), 0f, setOf(start.id))
        return best?.let { Plan(it, line(it, to)) }
    }

    private fun line(legs: List<Leg>, to: Goal): List<Dot> {
        val o = ArrayList<Dot>(); var d = 0f
        for (l in legs) {
            val a = area(l.map)!!; var last: P? = null
            for ((i, p) in l.path.pts.withIndex()) {
                last?.let { d += it.to(p) }; last = p
                if (i % 2 == 1 && i < l.path.pts.size - 1) continue
                val m = a.pin(p.x, p.y)
                val prev = o.lastOrNull()
                // 过光圈：画一道拱起来的弧
                if (i == 0 && prev != null) for (k in 1..HOP_DOTS) { val t = k / HOP_DOTS.toFloat(); o += Dot(prev.u + (m.x - prev.u) * t, prev.v + (m.y - prev.v) * t - kotlin.math.sin(t * 3.1416f) * 60, d, true) }
                else o += Dot(m.x, m.y, d, false)
            }
        }
        if (to.name.isNotEmpty() && o.isNotEmpty()) o += Dot(to.u, to.v, d, false)
        return o
    }

    /** 二叉堆：先拿出最小的 */
    private class Heap {
        private var k = FloatArray(256); private var v = IntArray(256); var size = 0; private set
        fun push(key: Float, value: Int) {
            if (size == k.size) { k = k.copyOf(size * 2); v = v.copyOf(size * 2) }
            var i = size++
            while (i > 0) { val p = (i - 1) / 2; if (k[p] <= key) break; k[i] = k[p]; v[i] = v[p]; i = p }
            k[i] = key; v[i] = value
        }
        fun pop(): Int {
            val r = v[0]; size--; val key = k[size]; val value = v[size]; var i = 0
            while (true) {
                var q = 2 * i + 1; if (q >= size) break
                if (q + 1 < size && k[q + 1] < k[q]) q++
                if (k[q] >= key) break
                k[i] = k[q]; v[i] = v[q]; i = q
            }
            k[i] = key; v[i] = value; return r
        }
    }

    companion object {
        /** 过一个光圈当成多走这么多米：能不绕光圈就不绕 */
        const val HOP = 40f
        private const val HOP_DOTS = 24
        /** 宠物跑起来一秒多少米（步速 0.8 × 1.5 米 × 跑步 1.85 倍，扣掉起步和拐弯） */
        const val SPEED = 2.1f
        fun minutes(len: Float): Int = (len / SPEED / 60).roundToInt()

        fun read(raw: ByteArray): MapNav {
            val buf = ByteBuffer.wrap(raw).order(ByteOrder.LITTLE_ENDIAN)
            require(raw.size > 8 && String(raw, 0, 4) == "NAV1") { "nav.bin" }
            buf.position(4); val n = buf.int; var at = 8 + n
            return MapNav(Json.parseToJsonElement(String(raw, 8, n)).jsonArray.map { e ->
                val o = e.jsonObject
                fun f(k: String) = o.getValue(k).jsonPrimitive.float
                fun i(k: String) = o.getValue(k).jsonPrimitive.int
                fun flat(k: String) = o.getValue(k).jsonArray.flatMap { row -> row.jsonArray.map { it.jsonPrimitive.float } }.toFloatArray()
                fun JsonObject.s(k: String) = getValue(k).jsonPrimitive.content
                fun JsonObject.p(x: String = "x", y: String = "y") = P(getValue(x).jsonPrimitive.float, getValue(y).jsonPrimitive.float)
                val len = i("len"); val cost = ByteArray(i("nx") * i("ny"))
                val z = Inflater(true); z.setInput(raw, at, len); var got = 0
                while (got < cost.size) { val k = z.inflate(cost, got, cost.size - got); require(k > 0) { "nav.bin" }; got += k }
                z.end(); at += len
                val id = o.s("id")
                Area(id, o.s("area"), f("x0"), f("y0"), f("g"), i("nx"), i("ny"), flat("m"), flat("s"), flat("r"),
                    (o.getValue("portals") as JsonArray).associate { it.jsonObject.s("to") to it.jsonObject.p() },
                    (o.getValue("gates") as JsonArray).map { it.jsonObject.let { q -> Gate(q.s("to"), q.p(), q.s("map"), q.p("ox", "oy")) } },
                    (o.getValue("dest") as JsonArray).map { it.jsonObject.let { q -> Goal(id, q.s("name"), q.p(), q.getValue("mx").jsonPrimitive.float, q.getValue("my").jsonPrimitive.float, q.s("room"), q.s("area"), q.s("scene")) } },
                    cost, o["sm"]?.jsonPrimitive?.float ?: 0f, (o["regions"] as? JsonArray).orEmpty().map { it.jsonObject.let { q -> Part(q.s("id"), q.getValue("b").jsonArray.map { v -> v.jsonPrimitive.float }.toFloatArray()) } })
            })
        }
    }
}
