package com.mengding.app.logic

/** 世界地图上一栋建筑（或一片田、一个广场）的名字。x、y = 建筑落地的地方，w、h = 图案宽高，都是地图格子；building = 是房子，不是一片地方；key = 没翻译的名字，导航按它找 */
data class MapPlace(val area: String, val name: String, val x: Float, val y: Float, val building: Boolean, val w: Float = 0f, val h: Float = 0f, val key: String = name)

/** 世界地图上建筑名字怎么摆：不互相压着，也尽量不挡别的有名字的房子；挤不下的先画成小金点，放大就出来。纯计算，单测覆盖 */
object MapNames {
    /** 一个地图格子不到这么多 dp 时，只写大地名 */
    const val SHOW_DP = .8f

    data class Box(val l: Float, val t: Float, val r: Float, val b: Float) {
        fun hits(o: Box) = l < o.r && r > o.l && t < o.b && b > o.t
        fun has(x: Float, y: Float) = x >= l && x <= r && y >= t && y <= b
        fun grow(d: Float) = Box(l - d, t - d, r + d, b + d)
    }

    /** 要摆的名字：x、y = 那个地方在屏幕上的位置，w、h = 字多大，picW、picH = 房子在屏幕上多大，solid = 别的名字不要挡住它（小摊、帐篷这些小东西不算） */
    data class Item(val x: Float, val y: Float, val w: Float, val h: Float, val building: Boolean, val picW: Float = 0f, val picH: Float = 0f, val solid: Boolean = true)

    /** 按顺序摆，先到先得。返回 null 的画成小点。gap = 名字离房子多远，taken = 已经被占的地方（大地名的名字） */
    fun layout(items: List<Item>, viewW: Float, gap: Float, taken: List<Box> = emptyList()): List<Box?> {
        val used = taken.toMutableList()
        val pics = items.map { if (it.building && it.solid && it.picW > 0) Box(it.x - it.picW / 2, it.y - it.picH * .9f, it.x + it.picW / 2, it.y) else null }
        val big = items.maxOfOrNull { it.picW }?.let { it * .3f } ?: 0f          // 大房子（钟楼、图书馆……）怎么都不挡
        return items.mapIndexed { i, a ->
            val under = a.y + gap; val over = a.y - a.picH - a.h - gap; val mid = a.y - a.picH / 2 - a.h / 2
            val side = a.w / 2 + a.picW / 2 + gap
            val tries = if (a.building) listOf(0f to under, -a.w * .35f to under, a.w * .35f to under, 0f to over, side to mid, -side to mid, -a.w * .35f to over, a.w * .35f to over)
            else listOf(0f to a.y - a.h / 2, 0f to a.y + a.h * .6f, 0f to a.y - a.h * 1.6f, -a.w * .6f to a.y - a.h / 2, a.w * .6f to a.y - a.h / 2)
            for (round in 0..1) for ((dx, y) in tries) {
                val x0 = a.x + dx - a.w / 2
                // 房子在屏幕里、名字却伸出左右边：挪回来，字能看全
                val x = if (a.x in 0f..viewW && a.w + gap * 2 < viewW) x0.coerceIn(gap, viewW - a.w - gap) else x0
                val b = Box(x, y, x + a.w, y + a.h); val wide = b.grow(gap / 2)
                if (used.any { it.hits(wide) }) continue
                if (pics.withIndex().any { (j, p) -> p != null && j != i && (round == 0 || p.r - p.l > big) && p.hits(wide) }) continue
                used += b
                return@mapIndexed b
            }
            null
        }
    }

    /** 小点要不要画：落在名字底下的不画 */
    fun dotVisible(x: Float, y: Float, boxes: List<Box>) = boxes.none { it.has(x, y) }

    /** 打开地图时的放大倍数：span 个格子横着刚好放得下，取整数倍，像素边才整齐；屏幕宽就用平时的 near，再小也得铺满屏幕（fill） */
    fun openScale(viewW: Int, span: Float, near: Float, fill: Float): Float =
        if (span <= 0f) near else (viewW / span).toInt().toFloat().coerceAtLeast(fill).coerceAtMost(maxOf(near, fill))
}
