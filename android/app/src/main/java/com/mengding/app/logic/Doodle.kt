package com.mengding.app.logic

/** 涂鸦板上的一笔。坐标都除以画板宽度，换大小重画不走样；erase = 橡皮 */
class DoodleStroke(val color: Int, val width: Float, val erase: Boolean) {
    var xy = FloatArray(64); private set
    var n = 0; private set
    fun add(x: Float, y: Float): Boolean {
        // 手指没怎么动就不记，免得同一处堆一大串点
        if (n > 0 && kotlin.math.hypot(x - xy[n * 2 - 2], y - xy[n * 2 - 1]) < 0.002f) return false
        if (n * 2 + 2 > xy.size) xy = xy.copyOf(xy.size * 2)
        xy[n * 2] = x; xy[n * 2 + 1] = y; n++
        return true
    }
    fun x(i: Int) = xy[i * 2]
    fun y(i: Int) = xy[i * 2 + 1]
}

/** 涂鸦板的内容和撤销重做。清空也算一步，能撤销 */
class Doodle(var board: Int = BOARDS[0]) {
    private var strokes = listOf<DoodleStroke>()
    private val past = ArrayDeque<List<DoodleStroke>>()
    private val next = ArrayDeque<List<DoodleStroke>>()
    val list get() = strokes
    val empty get() = strokes.none { !it.erase }
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = next.isNotEmpty()

    private fun set(s: List<DoodleStroke>) { past.addLast(strokes); if (past.size > 200) past.removeFirst(); next.clear(); strokes = s }
    fun add(s: DoodleStroke) { if (s.n > 0) set(strokes + s) }
    fun clear() { if (strokes.isNotEmpty()) set(emptyList()) }
    fun undo() { past.removeLastOrNull()?.let { next.addLast(strokes); strokes = it } }
    fun redo() { next.removeLastOrNull()?.let { past.addLast(strokes); strokes = it } }

    companion object {
        /** 画板宽 : 高 */
        const val RATIO = 3f / 4f
        val BOARDS = listOf(0xFFFFFFFF, 0xFFFFF6E3, 0xFFFFE6EA, 0xFFE3F4EA, 0xFFE4EFFC, 0xFFD9B68C, 0xFF2F4A40, 0xFF26242B).map { it.toInt() }
        val PENS = listOf(0xFF2E2A33, 0xFFFFFFFF, 0xFFE5484D, 0xFFF08A3C, 0xFFF5C23E, 0xFF2FA37E, 0xFF3F86E0, 0xFF9A66D8, 0xFFF08FB0, 0xFF8A5A3C).map { it.toInt() }
        /** 笔的粗细，占画板宽度的几分之几 */
        val WIDTHS = listOf(.006f, .012f, .022f, .04f, .07f)
        private fun light(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
        /** 换了板子后笔色看不清（黑板黑笔、白板白笔）就换成看得清的那支 */
        fun penFor(board: Int, pen: Int) = if (kotlin.math.abs(light(board) - light(pen)) >= 40) pen else if (light(board) > 128) PENS[0] else PENS[1]
    }
}
