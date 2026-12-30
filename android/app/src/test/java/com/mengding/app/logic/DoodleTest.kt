package com.mengding.app.logic

import com.mengding.app.data.Block
import com.mengding.app.data.BlockType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class DoodleTest {
    private fun line(erase: Boolean = false, n: Int = 5) = DoodleStroke(1, .01f, erase).apply { for (i in 0 until n) add(i * .1f, .5f) }

    @Test fun undoRedoAndClear() {
        val d = Doodle(); assertTrue(d.empty); assertFalse(d.canUndo)
        d.add(line()); d.add(line(erase = true)); assertEquals(2, d.list.size); assertFalse(d.empty)
        d.clear(); assertTrue(d.empty)
        d.undo(); assertEquals("清空能撤销", 2, d.list.size)
        d.undo(); d.undo(); assertTrue(d.empty); assertFalse(d.canUndo)
        d.redo(); assertEquals(1, d.list.size)
        d.add(line()); assertFalse("画了新的一笔，重做就没了", d.canRedo)
        d.add(DoodleStroke(1, .01f, false)); assertEquals("没有点的不算一笔", 2, d.list.size)
    }

    @Test fun onlyErasingIsStillBlank() { assertTrue(Doodle().apply { add(line(erase = true)) }.empty) }

    @Test fun longStrokeKeepsEveryPointButSkipsJitter() {
        val s = DoodleStroke(1, .01f, false)
        for (i in 0 until 1000) assertTrue(s.add(i * .003f, 0f))
        assertFalse(s.add(999 * .003f + .0005f, 0f))
        assertEquals(1000, s.n); assertEquals(999 * .003f, s.x(999), 1e-6f)
    }

    @Test fun penStaysVisibleOnEveryBoard() {
        fun l(c: Int) = ((c shr 16 and 255) * 299 + (c shr 8 and 255) * 587 + (c and 255) * 114) / 1000
        for (b in Doodle.BOARDS) for (p in Doodle.PENS) Doodle.penFor(b, p).let { assertTrue(kotlin.math.abs(l(it) - l(b)) >= 40) }
        assertEquals("看得清就不换", Doodle.PENS[2], Doodle.penFor(Doodle.BOARDS[0], Doodle.PENS[2]))
    }

    @Test fun insertsAtTheCaret() {
        var k = 0; fun id() = "n${k++}"
        val img = Block("img", BlockType.IMAGE, file = "x.png")
        val l = listOf(Block("a", text = "今天画画"), Block("b", text = "后面"))
        fun show(r: List<Block>?) = r!!.map { if (it.type == BlockType.TEXT) it.text else "图" }
        assertEquals(listOf("今天", "图", "画画", "后面"), show(NoteParas.insertAt(l, "a" to 2, img, ::id)))
        assertEquals(listOf("图", "今天画画", "后面"), show(NoteParas.insertAt(l, "a" to 0, img, ::id)))
        assertEquals("段尾，下面有字就不加空段", listOf("今天画画", "图", "后面"), show(NoteParas.insertAt(l, "a" to 4, img, ::id)))
        assertEquals("最后一段尾：补空段好接着写", listOf("今天画画", "后面", "图", ""), show(NoteParas.insertAt(l, "b" to 2, img, ::id)))
        assertEquals("空便签", listOf("", "图", ""), show(NoteParas.insertAt(listOf(Block("a")), "a" to 0, img, ::id)))
        assertNull(NoteParas.insertAt(l, null, img, ::id)); assertNull(NoteParas.insertAt(l, "没有" to 0, img, ::id))
    }
}
