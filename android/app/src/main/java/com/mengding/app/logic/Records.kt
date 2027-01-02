package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.MealLog
import com.mengding.app.data.PrivateState
import com.mengding.app.data.SleepLog
import com.mengding.app.data.WaterLog
import java.time.LocalDate

/** 改记录（统计 → 改今天和昨天的记录）的纯计算 */
object Records {
    fun waterOn(p: PrivateState, day: LocalDate): List<WaterLog> =
        p.water.filter { Time.dateOf(it.t) == day }.sortedBy { it.t }

    fun removeWater(p: PrivateState, log: WaterLog): PrivateState {
        val i = p.water.indexOf(log)
        return if (i < 0) p else p.copy(water = p.water.filterIndexed { k, _ -> k != i })
    }

    fun addWater(p: PrivateState, log: WaterLog): PrivateState =
        p.copy(water = (p.water + log).sortedBy { it.t }.takeLast(5000))

    /** at = null 是删掉这一餐；note = null 是原来写的不变 */
    fun setMeal(p: PrivateState, day: LocalDate, label: String, at: Long?, note: String? = null): PrivateState {
        val old = p.meals.firstOrNull { it.day == day.toString() && it.label == label }
        val rest = p.meals.filterNot { it.day == day.toString() && it.label == label }
        return p.copy(meals = if (at == null) rest else (rest + MealLog(day.toString(), label, at, note ?: old?.note ?: "")).sortedBy { it.t }.takeLast(3000))
    }

    /** 某一晚几点睡：中午 12 点以前算第二天凌晨 */
    fun bedAt(night: LocalDate, hhmm: String): Long =
        Time.at(if (Time.parse(hhmm).hour < 12) night.plusDays(1) else night, hhmm)

    /** 某一晚睡到几点：都算第二天 */
    fun wakeAt(night: LocalDate, hhmm: String): Long = Time.at(night.plusDays(1), hhmm)

    /** 改某一晚；睡和起都没了就整条删掉 */
    fun setSleep(p: PrivateState, night: LocalDate, f: (SleepLog) -> SleepLog): PrivateState {
        val key = night.toString()
        val next = f(p.sleeps.firstOrNull { it.day == key } ?: SleepLog(key))
        val rest = p.sleeps.filterNot { it.day == key }
        return p.copy(sleeps = if (next.bedAt == null && next.wakeAt == null) rest else (rest + next).sortedBy { it.day }.takeLast(1000))
    }

    /**
     * 改完今天的喝水记录后，达标奖励跟着对上：不够了就退回 10 萌点和这一天的连续天数，够了就补发。
     * 已经送出的免费领养不收回，也不会因为重新达标再送一次。
     */
    fun settleWater(st0: ConfigState, todayMl: Int): ConfigState {
        val st = Economy.freshDaily(st0)
        val met = todayMl >= st.settings.waterGoalMl
        if (met == st.daily.waterGoalAwarded) return st
        if (met) return Economy.waterGoal(st).first
        if (st.economy.points < 10) return st      // 奖励已经花掉、退不起：留着「已发」标记，重新达标也不再发
        val streak = (st.economy.waterStreak - 1).coerceAtLeast(0)
        return st.copy(
            economy = st.economy.copy(
                points = st.economy.points - 10, waterStreak = streak,
                lastWaterGoalDay = if (streak > 0) Time.today().minusDays(1).toString() else null,
            ),
            daily = st.daily.copy(waterGoalAwarded = false),
        )
    }
}
