package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Note
import com.mengding.app.data.NotesState
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Store
import com.mengding.app.data.Todo
import com.mengding.app.notify.Reminders
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** 待办：排序、时间说法、过期、旧存档能读、到点提醒一次、打勾不响 */
class TodosTest {
    private val now = Time.at(java.time.LocalDate.of(2026, 12, 26), "18:00")
    private fun t(id: String, d: String? = null, h: String? = null, c: Long = 0, done: Long = 0) = Todo(id, id, d, h, c, done)

    @Test fun newestFirstDoneSinks() {
        val l = listOf(t("a", c = 1), t("b", c = 3), t("c", c = 2, done = 5), t("d", c = 4, done = 9))
        assertEquals(listOf("b", "a", "d", "c"), Todos.sorted(l).map { it.id })
    }

    @Test fun words() {
        assertEquals("今天 18:30", Todos.whenText(t("a", "2026-12-26", "18:30"), now))
        assertEquals("昨天 20:00，已过期", Todos.whenText(t("a", "2026-12-25", "20:00"), now))
        assertEquals("昨天 20:00", Todos.whenText(t("a", "2026-12-25", "20:00", done = 1), now))
        assertEquals("明天 09:00", Todos.whenText(t("a", "2026-12-27", "09:00"), now))
        assertEquals("12月29日 09:30", Todos.whenText(t("a", "2026-12-29", "09:30"), now))
        assertEquals("2027年1月2日 09:30", Todos.whenText(t("a", "2027-01-02", "09:30"), now))
        assertNull(Todos.whenText(t("a"), now)); assertNull(Todos.whenText(t("a", "2026-12-29"), now)); assertNull(Todos.whenText(t("a", "坏的", "25:99"), now))
        assertTrue(Todos.late(t("a", "2026-12-26", "18:00"), now)); assertFalse(Todos.late(t("a", "2026-12-26", "18:01"), now)); assertFalse(Todos.late(t("a"), now))
    }

    @Test fun oldSavesStillRead() {
        val old = Store.json.decodeFromString(NotesState.serializer(), """{"notes":[{"id":"n1","title":"旧便签"}],"trash":[]}""")
        assertEquals("旧便签", old.notes.single().title); assertTrue(old.todos.isEmpty())
        assertEquals("只有内容", Store.json.decodeFromString(NotesState.serializer(), """{"todos":[{"id":"x","text":"只有内容"}]}""").todos.single().text)
        val s = NotesState(listOf(Note("n")), todos = listOf(t("a", "2026-12-26", "18:30", 1, 2)))
        assertEquals(s, Store.json.decodeFromString(NotesState.serializer(), Store.json.encodeToString(NotesState.serializer(), s)))
    }

    /** 到点提醒一次；没设时间的、打了勾的不响；通知编号不和别的提醒撞 */
    @Test fun remindsOnce() {
        val today = Time.today().toString()
        val from = Time.at(Time.today(), "00:00")
        val ts = listOf(t("a", today, "09:00"), t("b"), t("c", today, "10:00", done = 5))
        val f = Store::class.java.getDeclaredField("_notes").apply { isAccessible = true }
        @Suppress("UNCHECKED_CAST") val flow = f.get(Store) as kotlinx.coroutines.flow.MutableStateFlow<NotesState>
        val keep = flow.value
        try {
            flow.value = NotesState(todos = ts)
            val due = Reminders.upcoming(ConfigState(), PrivateState(), from).filter { it.kind == Reminders.Kind.TODO }
            assertEquals(listOf("a" to Time.at(Time.today(), "09:00")), due.map { it.extra to it.at })
            assertTrue(Reminders.upcoming(ConfigState(), PrivateState(), due[0].at).none { it.kind == Reminders.Kind.TODO })
        } finally { flow.value = keep }
        assertEquals("新类型只能加在最后", Reminders.Kind.TODO, Reminders.Kind.entries.last())
    }
}
