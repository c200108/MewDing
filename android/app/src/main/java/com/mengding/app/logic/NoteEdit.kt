package com.mengding.app.logic

import com.mengding.app.data.Block
import com.mengding.app.data.Note
import java.text.BreakIterator

/** 便签行间距：行高是字号的几倍 */
object NoteGap {
    val factors = listOf(1.25f, 1.5f, 1.8f, 2.2f)
    fun of(gap: Int) = factors.getOrElse(gap) { 1.5f }
    /** 相对标准的倍数，导出图片、网页时用 */
    fun scale(gap: Int) = of(gap) / 1.5f
}

/**
 * 便签编辑的撤销 / 重做。只记标题、正文、字体和行间距；提醒、置顶不算。
 * 连着打字合成一步：拼音还没选字、或者两次输入隔得很近就并到上一步，一步最多攒 [LONG] 毫秒。
 */
class NoteHistory(private val max: Int = 60) {
    data class Snap(val title: String, val blocks: List<Block>, val font: String, val lineGap: Int, val caret: Pair<String, Int>? = null) {
        fun sameAs(n: Note) = title == n.title && blocks == n.blocks && font == n.font && lineGap == n.lineGap
        fun into(n: Note) = n.copy(title = title, blocks = blocks, font = font, lineGap = lineGap)
        val files get() = blocks.mapNotNull { it.file }
    }

    private val past = ArrayDeque<Snap>()
    private val next = ArrayDeque<Snap>()
    private var openAt = 0L; private var lastAt = 0L
    private var open = false; private var composing = false
    val canUndo get() = past.isNotEmpty()
    val canRedo get() = next.isNotEmpty()

    /** 改动之前调。typing = 打字（可以并到上一步）；composing = 拼音还没选字 */
    fun record(before: Snap, now: Long, typing: Boolean = false, composing: Boolean = false) {
        next.clear()
        val join = typing && open && past.isNotEmpty() && (this.composing || (now - lastAt < GAP && now - openAt < LONG))
        if (!join) { past.addLast(before); while (past.size > max) past.removeFirst(); openAt = now }
        lastAt = now; open = typing; this.composing = typing && composing
    }

    fun undo(cur: Snap): Snap? = past.removeLastOrNull()?.also { next.addLast(cur); open = false }
    fun redo(cur: Snap): Snap? = next.removeLastOrNull()?.also { past.addLast(cur); open = false }

    companion object { const val GAP = 900L; const val LONG = 8000L; fun of(n: Note, caret: Pair<String, Int>?) = Snap(n.title, n.blocks, n.font, n.lineGap, caret) }
}

/** 长按选字：先只选手指底下那一个字，接着拖就按字扩。英文单词、数字仍旧整个选（系统自己的做法） */
object NoteSelect {
    /** a 是按下时、b 是现在手指底下的那个字；返回要选的范围，null = 用系统给的 */
    fun range(text: String, a: Int, b: Int): IntRange? {
        if (a !in text.indices || b !in text.indices) return null
        val c = text[a]
        if (c == '\n' || c.code < 128 && c.isLetterOrDigit()) return null
        val it = BreakIterator.getCharacterInstance().apply { setText(text) }
        fun start(i: Int) = if (it.isBoundary(i)) i else it.preceding(i).coerceAtLeast(0)
        fun end(i: Int) = it.following(i).let { e -> if (e == BreakIterator.DONE) text.length else e }
        val s = start(minOf(a, b)); val e = end(maxOf(a, b))
        return if (e > s) s until e else null
    }
}
