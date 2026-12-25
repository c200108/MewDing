package com.mengding.app.logic

import com.mengding.app.data.CustomLog
import com.mengding.app.data.CustomReminder
import java.time.YearMonth

/** 自定义提醒的完成记录（纯计算）。只看留下的记录，没有记录的日子不说「没做」：那天可能还没建这条提醒 */
object CustomHistory {
    enum class State { NONE, SKIP, PART, DONE }

    /** total = 一天该做几次；间隔型没有固定次数，是 0 */
    data class Day(val state: State, val done: Int, val total: Int)

    data class Month(val days: Int, val times: Int)

    fun of(r: CustomReminder, logs: List<CustomLog>): Day {
        val did = logs.filter { !it.skipped }
        if (r.mode == "interval") return Day(if (did.isNotEmpty()) State.DONE else if (logs.isNotEmpty()) State.SKIP else State.NONE, did.size, 0)
        val total = Customs.slots(r).size
        val done = did.size
        return Day(when {
            done == 0 -> if (logs.isNotEmpty()) State.SKIP else State.NONE
            done >= total -> State.DONE
            else -> State.PART
        }, done, maxOf(total, done))
    }

    fun month(r: CustomReminder, logs: Map<String, List<CustomLog>>, m: YearMonth): Month {
        val done = logs.filterKeys { it.startsWith("$m-") }.mapValues { (_, l) -> of(r, l).done }.values
        return Month(done.count { it > 0 }, done.sum())
    }
}
