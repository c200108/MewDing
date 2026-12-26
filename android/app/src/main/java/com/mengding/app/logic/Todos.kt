package com.mengding.app.logic

import android.content.Context
import com.mengding.app.data.Store
import com.mengding.app.data.Todo
import com.mengding.app.notify.Notifier
import com.mengding.app.notify.Reminders
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** 待办清单（便签页里的「待办」）。只是给自己记事：打勾不影响宠物，也不发萌点 */
object Todos {
    const val MAX = 200

    /** 到点时间；没设时间、存坏了都是 null */
    fun at(t: Todo): Long? {
        val d = t.date?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
        val h = t.time?.takeIf { runCatching { java.time.LocalTime.parse(it) }.isSuccess } ?: return null
        return Time.at(d, h)
    }

    /** 没做完的在上面，新的在前；做完的沉底，刚做完的在前 */
    fun sorted(list: List<Todo>): List<Todo> =
        list.filter { it.doneAt == 0L }.sortedByDescending { it.createdAt } + list.filter { it.doneAt > 0 }.sortedByDescending { it.doneAt }

    fun late(t: Todo, now: Long) = t.doneAt == 0L && (at(t) ?: Long.MAX_VALUE) <= now

    /** 「今天 18:00」「昨天 20:00，已过期」「12月29日 09:30」 */
    fun whenText(t: Todo, now: Long): String? {
        val at = at(t) ?: return null
        val d = Time.dateOf(at); val today = Time.dateOf(now)
        val day = when (ChronoUnit.DAYS.between(today, d)) {
            0L -> tr("今天"); 1L -> tr("明天"); -1L -> tr("昨天")
            else -> if (d.year == today.year) tr("{0}月{1}日", d.monthValue, d.dayOfMonth) else tr("{0}年{1}月{2}日", d.year, d.monthValue, d.dayOfMonth)
        }
        val s = "$day ${Time.hm(at)}"
        return if (late(t, now)) tr("{0}，已过期", s) else s
    }

    fun save(ctx: Context, t: Todo) {
        val one = t.copy(text = t.text.trim().take(MAX))
        if (one.text.isEmpty()) return
        Store.updateNotes { s -> s.copy(todos = if (s.todos.any { it.id == one.id }) s.todos.map { if (it.id == one.id) one else it } else s.todos + one) }
        after(ctx, one.id)
    }

    fun toggle(ctx: Context, id: String) {
        Store.updateNotes { s -> s.copy(todos = s.todos.map { if (it.id == id) it.copy(doneAt = if (it.doneAt > 0) 0 else Time.now()) else it }) }
        after(ctx, id)
    }

    fun delete(ctx: Context, id: String) {
        Store.updateNotes { s -> s.copy(todos = s.todos.filterNot { it.id == id }) }
        after(ctx, id)
    }

    /** 收掉已经弹出来的那条提醒，闹钟重排 */
    private fun after(ctx: Context, id: String) { Notifier.cancelTodo(ctx, id); Reminders.reschedule(ctx) }
}
