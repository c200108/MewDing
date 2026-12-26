package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.PrivateState
import com.mengding.app.data.SleepLog
import com.mengding.app.logic.HealthData.Span
import com.mengding.app.logic.PhoneLog.Mark
import com.mengding.app.logic.PhoneLog.Screen
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 神秘任务、手机计步、夜里没亮屏的时间。时间都是传进去的，不动系统时间 */
class SecretTaskTest {
    private val d = LocalDate.of(2026, 12, 26)
    private fun t(day: LocalDate, h: Int, m: Int = 0) = day.atTime(h, m).atZone(java.time.ZoneId.systemDefault()).toInstant().toEpochMilli()
    private val h = 3_600_000L

    @Test fun oneSecretPerDayAndOnlyWhatThePhoneCanDo() {
        val seen = (0L until 200).map { Tasks.drawSecret(d.plusDays(it), true, true) }
        assertEquals("同一天抽到的一样", seen, (0L until 200).map { Tasks.drawSecret(d.plusDays(it), true, true) })
        assertEquals("每一条都有机会", Tasks.secrets.map { it.key }.toSet(), seen.toSet())
        assertTrue((0L until 200).none { Tasks.drawSecret(d.plusDays(it), false, false) in listOf("steps", "night") })
        Tasks.secrets.forEach { assertTrue(it.pts <= 50); assertTrue(Tasks.pool.none { p -> p.key == it.key }) }
    }

    @Test fun revealOnceAndSwapOnlyWalking() {
        val a = Tasks.reveal(ConfigState(), true, false)
        assertTrue(a.daily.mystery.isNotEmpty())
        assertEquals("再揭不变", a, Tasks.reveal(a, false, true))
        val walk = a.copy(daily = a.daily.copy(mystery = "steps"))
        assertFalse("不愿意给权限换一条", Tasks.reveal(walk, true, false, again = true).daily.mystery == "steps")
        val mood = a.copy(daily = a.daily.copy(mystery = "mood"))
        assertEquals("别的不能换", "mood", Tasks.reveal(mood, true, false, again = true).daily.mystery)
        assertEquals("第二天重新盖上", "", Economy.freshDaily(a.copy(daily = a.daily.copy(date = "2020-01-01"))).daily.mystery)
    }

    @Test fun claimSecretOnceAndNotPartOfBonus() {
        val s0 = Economy.freshDaily(ConfigState()).let { it.copy(daily = it.daily.copy(mystery = "steps", steps = 2999)) }
        assertEquals(0, Tasks.claimSecret(s0, PrivateState()).second)
        val (s1, g) = Tasks.claimSecret(s0.copy(daily = s0.daily.copy(steps = 3000)), PrivateState())
        assertEquals(30, g); assertEquals(30, s1.economy.points); assertFalse(s1.daily.tasksBonus)
        assertEquals(0, Tasks.claimSecret(s1, PrivateState()).second)
        assertEquals("没揭开不能领", 0, Tasks.claimSecret(Economy.freshDaily(ConfigState()), PrivateState()).second)
    }

    @Test fun nightTaskNeedsBothTimes() {
        val y = Time.today().minusDays(1).toString()
        fun p(wake: Long?) = PrivateState(sleeps = listOf(SleepLog(y, bedAt = 1, wakeAt = wake)))
        assertFalse(Tasks.done("night", ConfigState(), p(null)))
        assertTrue(Tasks.done("night", ConfigState(), p(2)))
    }

    @Test fun stepsCountOnlyTodayAndSurviveRestart() {
        val a = Mark(5000, t(d, 9)); val boot = t(d.minusDays(3), 8)
        assertEquals("第一次读不知道之前几步是今天的", 0, PhoneLog.stepsAdded(null, a, boot))
        assertEquals(1200, PhoneLog.stepsAdded(a, Mark(6200, t(d, 10)), boot))
        assertEquals("隔天从现在算起", 0, PhoneLog.stepsAdded(Mark(5000, t(d.minusDays(1), 23)), a, boot))
        assertEquals("重启后从 0 数", 300, PhoneLog.stepsAdded(a, Mark(300, t(d, 12)), t(d, 11)))
        assertEquals("重启后数得比之前还多也对", 5100, PhoneLog.stepsAdded(Mark(100, t(d, 9)), Mark(5100, t(d, 12)), t(d, 11)))
        assertEquals("一分钟走两万步是读数乱跳", 0, PhoneLog.stepsAdded(a, Mark(25000, t(d, 9, 1)), boot))
        assertEquals("时间往回调过", 0, PhoneLog.stepsAdded(a, Mark(5100, t(d, 8)), boot))
    }

    @Test fun longestDarkTimeOfTheNight() {
        val y = d.minusDays(1)
        var s = PhoneLog.off(Screen(), t(y, 21)); s = PhoneLog.on(s, t(y, 21, 30))
        s = PhoneLog.off(s, t(y, 23, 40))
        s = PhoneLog.on(s, t(d, 3)); s = PhoneLog.off(s, t(d, 3) + 60_000)          // 半夜看一眼时间，接着算
        s = PhoneLog.on(s, t(d, 7, 20))
        assertEquals(Span(t(y, 23, 40), t(d, 7, 20)), PhoneLog.night(s, y))
        s = PhoneLog.on(PhoneLog.off(s, t(d, 13)), t(d, 15))                       // 午睡不算
        assertEquals(Span(t(y, 23, 40), t(d, 7, 20)), PhoneLog.night(s, y))
        assertNull(PhoneLog.night(s, d))
        assertEquals("存了再读一样", s, PhoneLog.unpack(PhoneLog.pack(s)))
        assertEquals("读坏了当没有", Screen(), PhoneLog.unpack("乱写"))
        assertEquals(Screen(), PhoneLog.unpack(null))
        val later = PhoneLog.on(PhoneLog.off(s, t(d.plusDays(4), 9)), t(d.plusDays(4), 10))
        assertEquals("只留 3 天", 1, later.spans.size)
    }

    @Test fun poweredOffCountsButUnknownWakeDoesNot() {
        val y = d.minusDays(1); val off = PhoneLog.off(Screen(), t(y, 23))
        assertEquals("关机一夜，算到开机", Span(t(y, 23), t(d, 7)), PhoneLog.night(PhoneLog.resume(off, t(d, 7) + 40_000, t(d, 7), true), y))
        assertEquals("服务被杀、不知道几点亮的，不猜", Screen(), PhoneLog.resume(off, t(d, 9), t(y, 8), true))
        assertEquals("夜里自动重启、屏幕还黑着，接着等", off, PhoneLog.resume(off, t(d, 3), t(d, 3), false))
        assertTrue(t(d, 7) - t(y, 23) == 8 * h)
    }
}
