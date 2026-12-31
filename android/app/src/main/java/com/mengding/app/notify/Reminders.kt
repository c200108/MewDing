package com.mengding.app.notify

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import com.mengding.app.data.ConfigState
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Customs
import com.mengding.app.logic.Period
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import java.time.LocalDate
import java.time.LocalTime

/**
 * 提醒引擎。只排一个闹钟：最近的那一条提醒；闹钟响了就把到点的都发出去，再排下一个。
 * 所有时间按手机当地时区；手机改时区、重启后由 [BootReceiver] 重新排。
 */
object Reminders {
    /** 新的只能往后加：通知 id 按序号算（[Notifier.idFor]） */
    enum class Kind { WATER, MEAL, SLEEP_PRE, SLEEP, MORNING, PERIOD_SOON, PERIOD_CARE, CARE_SOON, CARE_TIP, NOTE, CUSTOM, TEST, TODO }

    data class Due(val kind: Kind, val at: Long, val extra: String = "")

    fun upcoming(st: ConfigState, p: PrivateState, from: Long, hours: Int = 30): List<Due> {
        val out = mutableListOf<Due>()
        val s = st.settings
        val today = Time.today()
        val until = from + hours * 3_600_000L
        val wake = Time.parse(st.profile.wake)
        val sleep = Time.parse(st.profile.sleep)
        val forecast = if (Period.enabled(st)) com.mengding.app.logic.PeriodLog.forecast(p) else null

        for (offset in -1..1) {
            val day = today.plusDays(offset.toLong())
            val isToday = day == today

            if (s.waterOn) {
                val off = isToday && st.daily.date == day.toString() && st.daily.waterOff
                if (!off) com.mengding.app.logic.WaterPlan.times(s, p, day, wake, sleep).forEach { out += Due(Kind.WATER, it) }
            }
            if (s.mealOn) {
                for (m in st.profile.meals) {
                    if (p.meals.any { it.day == day.toString() && it.label == m.label }) continue
                    out += Due(Kind.MEAL, Time.at(day, m.time), m.label)
                }
            }
            if (s.sleepOn) {
                val bedDone = p.sleeps.any { it.day == day.toString() && it.bedAt != null }
                if (!bedDone) {
                    // 睡觉时间如果在凌晨（例如 00:30），属于前一晚
                    val bedDay = if (sleep < LocalTime.of(5, 0)) day.plusDays(1) else day
                    out += Due(Kind.SLEEP_PRE, Time.at(bedDay, sleep.minusMinutes(30)))
                    out += Due(Kind.SLEEP, Time.at(bedDay, sleep))
                }
                val lastNight = day.minusDays(1).toString()
                if (p.sleeps.none { it.day == lastNight && it.wakeAt != null }) {
                    out += Due(Kind.MORNING, Time.at(day, wake.plusMinutes(10)))
                }
            }
            if (forecast?.nextStart != null) {
                val soon = forecast.nextStart.minusDays(s.periodAdvanceDays.toLong())
                if (soon == day) out += Due(Kind.PERIOD_SOON, Time.at(day, "09:00"))
                if (s.careTips && inPeriod(day, p, forecast)) out += Due(Kind.PERIOD_CARE, Time.at(day, "10:00"))
            }
            // 自定义提醒：固定时刻型做完的那个时刻不再响；间隔型和喝水一样，勿扰时段里不响；今天跳过了就都不响。
            // extra = "id|08:00"；间隔型跨午夜的时刻（早于开始时间）算到第二天
            for (r in p.customs) {
                if (!Customs.activeOn(r, day)) continue
                val start = Time.parse(r.from)
                for (t in Customs.pending(r, p, day)) {
                    val interval = r.mode == "interval"
                    if (interval && s.quietOn && Time.inWindow(t, Time.parse(s.quietStart), Time.parse(s.quietEnd))) continue
                    val at = if (interval && t < start) Time.at(day.plusDays(1), t) else Time.at(day, t)
                    out += Due(Kind.CUSTOM, at, "${r.id}|${Time.fmt(t)}")
                }
            }
            // 便签定时提醒
            for (n in Store.notesNow.notes) {
                val r = n.reminder ?: continue
                if (r.enabled && noteOn(r, day)) out += Due(Kind.NOTE, Time.at(day, r.time), n.id)
            }
            if (Period.careEnabled(st) && s.careModeOn) {
                for (c in p.care) {
                    val n = Period.careNext(c, day) ?: continue
                    if (n.minusDays(2) == day) out += Due(Kind.CARE_SOON, Time.at(day, "09:00"), c.id)
                    if (Period.careInPeriod(c, day)) out += Due(Kind.CARE_TIP, Time.at(day, "10:30"), c.id)
                }
            }
        }
        // 待办到点提醒一次；打了勾的不响
        for (t in Store.notesNow.todos) if (t.doneAt == 0L) com.mengding.app.logic.Todos.at(t)?.let { out += Due(Kind.TODO, it, t.id) }
        for (z in st.snoozes) {
            runCatching { Kind.valueOf(z.kind) }.getOrNull()?.let { out += Due(it, z.at, z.extra) }
        }
        return out.filter { it.at > from && it.at <= until }.sortedBy { it.at }
    }

    /** 打卡后，同一件事还没响的「稍后提醒」就不用再响了。extra 用来再挑是哪一餐、哪条自定义提醒 */
    fun withoutSnooze(list: List<com.mengding.app.data.Snooze>, kinds: Set<Kind>, extra: (String) -> Boolean = { true }) =
        list.filterNot { z -> kinds.any { it.name == z.kind } && extra(z.extra) }

    /** 便签提醒在这一天要不要响。工作日和休息日按法定放假、调休算（logic/Workdays.kt） */
    fun noteOn(r: com.mengding.app.data.NoteReminder, day: LocalDate): Boolean = when (r.repeat) {
        com.mengding.app.data.Repeat.ONCE -> r.date == day.toString()
        com.mengding.app.data.Repeat.DAILY -> true
        com.mengding.app.data.Repeat.WORKDAYS -> com.mengding.app.logic.Workdays.isWorkday(day)
        com.mengding.app.data.Repeat.WEEKENDS -> !com.mengding.app.logic.Workdays.isWorkday(day)
        com.mengding.app.data.Repeat.DATES -> day.toString() in r.dates
    }

    /** 便签提醒下一次什么时候响（往后找一年） */
    fun noteNext(r: com.mengding.app.data.NoteReminder, from: Long = Time.now()): Long? {
        if (!r.enabled) return null
        var d = Time.dateOf(from)
        repeat(370) {
            if (noteOn(r, d)) {
                val t = Time.at(d, r.time)
                if (t > from) return t
            }
            d = d.plusDays(1)
        }
        return null
    }

    private fun inPeriod(day: LocalDate, p: PrivateState, f: Period.Forecast): Boolean {
        if (day.toString() in p.periodDays) return true
        val c = f.current ?: return false
        return !day.isBefore(c.start) && day.isBefore(c.start.plusDays(f.periodLen.toLong()))
    }

    private fun pending(ctx: Context): PendingIntent = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java),
        PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE,
    )

    fun canExact(ctx: Context): Boolean {
        val am = ctx.getSystemService(AlarmManager::class.java)
        return Build.VERSION.SDK_INT < 31 || am.canScheduleExactAlarms()
    }

    fun reschedule(ctx: Context) {
        val am = ctx.getSystemService(AlarmManager::class.java)
        val now = Time.now()
        val next = upcoming(Store.cfg, Store.priv, now).firstOrNull()?.at
        val pi = pending(ctx)
        // 最多隔 12 小时醒一次重新看，这样很久以后的便签提醒也不会漏
        val at = minOf(next ?: Long.MAX_VALUE, now + 12 * 3_600_000L)
        if (canExact(ctx)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, pi)
        Store.update { it.copy(alarmAt = at, scheduledAt = now, scheduledUp = android.os.SystemClock.elapsedRealtime()) }
    }

    /** 首页顶部「哪条提醒晚了没响」：打开 App 时 [checkMissed] 发现了就亮，点进体检或关掉后熄 */
    val missedNotice = kotlinx.coroutines.flow.MutableStateFlow<Due?>(null)

    private const val DAY = 24 * 3_600_000L

    /** 首页真的显示出来了才记：一天最多提示一次 */
    fun missedShown() = Store.update { it.copy(missedToldAt = Time.now()) }

    /** 点掉：7 天内不再提示 */
    fun missedDismiss() { missedNotice.value = null; Store.update { it.copy(missedMuteUntil = Time.now() + 7 * DAY) } }

    /**
     * 打开 App 时先查有没有漏响（要在 reschedule 之前调，reschedule 会把「排过的时间」更新到现在，下次就不会重复提示），有就亮提示并重排。
     * 不动 lastAlarmCheck：进程如果是被晚到的闹钟拉起来的，fire 还要靠它补发最近 10 分钟的提醒。
     */
    fun checkMissed(ctx: Context) {
        val now = Time.now()
        if (missed(Store.cfg, Store.priv, now).isEmpty()) return
        missedToTell(Store.cfg, Store.priv, now, android.os.SystemClock.elapsedRealtime())?.let { missedNotice.value = it }
        reschedule(ctx)
    }

    /**
     * 漏响的里面值得跟用户说的那一条（最近的），没有就是 null。手机关过机、改过时间、刚从旧版升级上来（没记过开机时长）都不说；
     * 喝水、睡前预告过了就过了，也不说。一天最多一次，点掉后 7 天不说
     */
    fun missedToTell(st: ConfigState, p: PrivateState, now: Long, up: Long): Due? {
        if (now - st.missedToldAt in 0 until DAY || st.missedMuteUntil - now in 1..7 * DAY) return null
        // 按开机时长推算现在该是几点：对不上就是中间关过机或者改过时间
        val expect = st.scheduledAt + (up - st.scheduledUp)
        if (st.scheduledUp <= 0 || up < st.scheduledUp || kotlin.math.abs(expect - now) > 5 * 60_000L) return null
        return missed(st, p, now).lastOrNull { it.kind != Kind.WATER && it.kind != Kind.SLEEP_PRE }
    }

    /** 能查的几项都正常、自启动也确认过：不用再叫人去体检 */
    fun allGood(ctx: Context) = com.mengding.app.logic.Perms.let { it.notifications(ctx) && it.exactAlarm(ctx) && it.battery(ctx) } &&
        Store.cfg.settings.autostartChecked && Notifier.ringProblem(ctx) == null

    /** 闹钟还挂在系统里吗（被清理、强停后会没了） */
    fun alarmPending(ctx: Context): Boolean = PendingIntent.getBroadcast(
        ctx, 1, Intent(ctx, AlarmReceiver::class.java), PendingIntent.FLAG_NO_CREATE or PendingIntent.FLAG_IMMUTABLE,
    ) != null

    /** 发一条测试提醒：走和真提醒完全一样的路径（排进闹钟 → AlarmReceiver → fire → 通知 + 桌面气泡） */
    fun test(ctx: Context, seconds: Int) {
        Store.update { st -> st.copy(snoozes = (st.snoozes + com.mengding.app.data.Snooze(Kind.TEST.name, Time.now() + seconds * 1000L)).takeLast(20)) }
        reschedule(ctx)
    }

    /**
     * 应该响却没响的提醒：上次闹钟检查之后、到现在 30 分钟之前就该响的（手机把闹钟清掉、App 被强停时会这样）。
     * 打开 App 时检查，有就在首页顶部提示去体检。
     */
    fun missed(st: ConfigState, p: PrivateState, now: Long): List<Due> {
        // 从「最后一次闹钟响过」和「最后一次排闹钟」里较晚的那个往后看：期间新加的、改过时间的提醒不算漏响
        val from = maxOf(st.lastAlarmCheck, st.scheduledAt)
        if (from <= 0) return emptyList()
        return upcoming(st, p, from, hours = 48).filter { it.at <= now - 30 * 60_000L && it.kind != Kind.TEST }
    }

    fun nextTime(): Long? = upcoming(Store.cfg, Store.priv, Time.now()).firstOrNull()?.at

    /**
     * 从哪个时刻往后找该响的。太久没检查（关机、被杀），只补发最近 10 分钟的，免得一下子弹一堆；
     * 手机时间往回拨过（上次检查在「将来」）也按最近 10 分钟算，不然要等时间追上来才会再响。
     */
    fun fireFrom(lastCheck: Long, now: Long): Long = maxOf(lastCheck.takeIf { it <= now } ?: 0L, now - 10 * 60_000L)

    /** 闹钟响了：把到点的提醒都发出去 */
    fun fire(ctx: Context) {
        val now = Time.now()
        Store.update { PetSim.simulate(it, now) }
        val st = Store.cfg
        val from = fireFrom(st.lastAlarmCheck, now)
        val due = upcoming(st, Store.priv, from).filter { it.at <= now + 60_000L }
        // 同类只发最新的一条
        due.groupBy { it.kind to it.extra }.values.map { it.last() }.forEach { Notifier.remind(ctx, it) }
        Store.update { s ->
            s.copy(lastAlarmCheck = now, snoozes = s.snoozes.filter { it.at > now + 60_000L })
        }
        reschedule(ctx)
    }
}
