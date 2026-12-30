package com.mengding.app.logic

import com.mengding.app.data.Block
import com.mengding.app.data.Note
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 便签的撤销重做、长按选字、行间距 */
class NoteEditTest {
    private fun snap(t: String, f: String? = null) = NoteHistory.Snap("", listOf(Block("a", text = t, file = f)), "", 1, "a" to t.length)

    @Test fun typingFastIsOneStep() {
        val h = NoteHistory()
        h.record(snap(""), 1000, typing = true); h.record(snap("一"), 1300, typing = true); h.record(snap("一二"), 1700, typing = true)
        h.record(snap("一二三"), 5000, typing = true)   // 停了一会儿：新的一步
        assertEquals(snap("一二三"), h.undo(snap("一二三四")))
        assertEquals(snap(""), h.undo(snap("一二三")))
        assertNull(h.undo(snap("")))
        assertEquals(snap("一二三"), h.redo(snap("")))
        assertEquals(snap("一二三四"), h.redo(snap("一二三")))
        assertFalse(h.canRedo)
    }

    @Test fun pinyinIsNeverLeftHalfTyped() {
        val h = NoteHistory()
        h.record(snap("好"), 0, typing = true, composing = true)
        h.record(snap("好n"), 5000, typing = true, composing = true)
        h.record(snap("好ni"), 20_000, typing = true)   // 选好了字
        assertEquals("想很久才选字，也回到打拼音之前", snap("好"), h.undo(snap("好你")))
    }

    @Test fun longTypingIsSplitAndFormatIsItsOwnStep() {
        val h = NoteHistory()
        for (i in 0..20) h.record(snap("字".repeat(i)), i * 500L, typing = true)
        var n = 0; while (h.undo(snap("x")) != null) n++
        assertEquals("一口气打 10 秒分成两步", 2, n)
        h.record(snap("a"), 0, typing = true); h.record(snap("ab"), 100); h.record(snap("abc"), 200, typing = true)
        n = 0; while (h.undo(snap("x")) != null) n++
        assertEquals(3, n)
    }

    @Test fun newChangeDropsRedoAndOldStepsFallOff() {
        val h = NoteHistory(3)
        for (i in 1..5) h.record(snap("$i"), i * 10_000L)
        assertEquals(snap("5"), h.undo(snap("6"))); assertTrue(h.canRedo)
        h.record(snap("5"), 99_000); assertFalse(h.canRedo)
        var n = 0; while (h.undo(snap("x")) != null) n++
        assertEquals(3, n)
    }

    @Test fun undoKeepsReminderAndPin() {
        val n = Note("n", title = "新", pinned = true, blocks = listOf(Block("a", text = "新的")), font = "x", lineGap = 3)
        val back = snap("旧的").into(n)
        assertTrue(back.pinned); assertEquals("旧的", back.blocks[0].text); assertEquals(1, back.lineGap); assertEquals("", back.font)
        assertTrue(NoteHistory.of(n, null).sameAs(n.copy(pinned = false, updatedAt = 9)))
        assertEquals(listOf("p.jpg"), snap("", "p.jpg").files)
    }

    @Test fun longPressPicksOneChineseCharacter() {
        val t = "今天喝水 water 8杯\n🐱猫"
        assertEquals("天", t.substring(NoteSelect.range(t, 1, 1)!!))
        assertEquals("往右拖", "天喝水", t.substring(NoteSelect.range(t, 1, 3)!!))
        assertEquals("往左拖", "今天喝", t.substring(NoteSelect.range(t, 2, 0)!!))
        assertNull("英文单词、数字用系统的整词", NoteSelect.range(t, 6, 6))
        assertNull(NoteSelect.range(t, 11, 11))
        val cat = t.indexOf("🐱")
        assertEquals("表情不会切成两半", "🐱", t.substring(NoteSelect.range(t, cat + 1, cat + 1)!!))
        assertNull(NoteSelect.range("", 0, 0)); assertNull(NoteSelect.range(t, t.indexOf('\n'), 0))
    }

    @Test fun lineGapDefaultsToTheOldLook() {
        assertEquals(1.5f, NoteGap.of(Note("a").lineGap)); assertEquals(1f, NoteGap.scale(1)); assertEquals(1.5f, NoteGap.of(99))
        assertEquals(NoteGap.factors, NoteGap.factors.sorted())
    }
}
