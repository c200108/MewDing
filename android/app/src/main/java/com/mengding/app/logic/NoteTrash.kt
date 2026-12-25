package com.mengding.app.logic

import com.mengding.app.data.Note
import com.mengding.app.data.NotesState
import com.mengding.app.data.Store
import com.mengding.app.data.TrashedNote

/** 便签回收站：删掉的便签留 [KEEP_DAYS] 天，图片、录音、视频也先不删 */
object NoteTrash {
    const val KEEP_DAYS = 30
    private const val DAY = 86_400_000L

    // ---------- 纯逻辑（单测覆盖） ----------

    /** note 用传进来的这份（编辑页里可能有还没存的改动） */
    fun put(s: NotesState, note: Note, now: Long): NotesState = s.copy(
        notes = s.notes.filterNot { it.id == note.id },
        trash = s.trash.filterNot { it.note.id == note.id } + TrashedNote(note, now),
    )

    fun restored(s: NotesState, id: String): NotesState {
        val t = s.trash.firstOrNull { it.note.id == id } ?: return s
        return s.copy(notes = s.notes.filterNot { it.id == id } + t.note, trash = s.trash - t)
    }

    fun expired(s: NotesState, now: Long): List<TrashedNote> = s.trash.filter { now - it.deletedAt >= KEEP_DAYS * DAY }

    fun daysLeft(t: TrashedNote, now: Long): Int = (KEEP_DAYS - ((now - t.deletedAt) / DAY).toInt()).coerceIn(1, KEEP_DAYS)

    // ---------- 读写 ----------

    fun moveIn(note: Note) = Store.updateNotes { put(it, note, Time.now()) }
    fun restore(id: String) = Store.updateNotes { restored(it, id) }

    /** 彻底删掉：先从列表里去掉，再删图片、录音、视频 */
    fun purge(items: List<TrashedNote>) {
        if (items.isEmpty()) return
        val ids = items.map { it.note.id }.toSet()
        Store.updateNotes { s -> s.copy(trash = s.trash.filterNot { it.note.id in ids }) }
        val alive = Store.notesNow.notes.map { it.id }.toSet()
        items.filter { it.note.id !in alive }.forEach { t ->
            t.note.blocks.forEach { NoteMedia.delete(it.file) }
            runCatching { NoteVideo.files.deleteNote(t.note.id) }
        }
    }

    fun purgeExpired() = purge(expired(Store.notesNow, Time.now()))
}
