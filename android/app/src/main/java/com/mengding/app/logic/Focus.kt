package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.FocusRun

/** 陪你专注的规则。时间到了才算完整；中途退出不给萌点，也不扣什么 */
object Focus {
    val LENGTHS = listOf(15, 25, 45)
    const val DEFAULT = 25
    const val POINTS = 5
    const val DAILY = 4

    fun start(st: ConfigState, minutes: Int, now: Long): ConfigState = if (st.focus != null) st else st.copy(focus = FocusRun(now, now + minutes * 60_000L, minutes))

    fun cancel(st: ConfigState): ConfigState = st.copy(focus = null)

    /** 还剩多久；手机时间被往回拨过的话，最多按整段算 */
    fun left(f: FocusRun, now: Long): Long = (f.endAt - now).coerceIn(0L, f.minutes * 60_000L)

    /** 到点了就结算，返回得到几个萌点；没到点或没在专注返回 null */
    fun settle(st0: ConfigState, now: Long): Pair<ConfigState, Int>? {
        val f = st0.focus ?: return null
        if (now < f.endAt) return null
        val st = Economy.freshDaily(st0)
        val gain = if (st.daily.focusDone < DAILY) POINTS else 0
        return st.copy(focus = null, economy = st.economy.copy(points = st.economy.points + gain), daily = st.daily.copy(focusDone = st.daily.focusDone + 1)) to gain
    }

    fun doneToday(st: ConfigState): Int = if (st.daily.date == Time.todayStr()) st.daily.focusDone else 0
}
