package com.mengding.app.logic

import com.mengding.app.data.PrivateState
import com.mengding.app.data.Settings
import com.mengding.app.data.WaterLog
import java.time.LocalDate
import java.time.LocalTime

/** 喝的是什么。都按同样的毫升算进今天的总量 */
object Drinks {
    data class Kind(val key: String, val name: String)

    val all = listOf(Kind("water", tr("水")), Kind("tea", tr("茶")), Kind("coffee", tr("咖啡")), Kind("milk", tr("奶")), Kind("other", tr("其他")))

    fun name(key: String) = all.firstOrNull { it.key == key }?.name ?: tr("其他")

    /** 各种饮品喝了多少，多的在前；没喝的不列 */
    fun share(logs: List<WaterLog>): List<Pair<Kind, Int>> = all.map { k ->
        k to logs.filter { l -> l.kind == k.key || (k.key == "other" && all.none { it.key == l.kind }) }.sumOf { it.ml }
    }.filter { it.second > 0 }.sortedByDescending { it.second }
}

/**
 * 喝水提醒几点响。
 *  - 固定间隔：从起床时间起，每隔设好的分钟数响一次。
 *  - 按进度（默认）：从上一杯（没喝过就从起床）起算；剩下的时间不够把剩下的杯数喝完，就提醒得勤一点，但最多勤到原间隔的六成、且不短于 30 分钟。
 * 只由设置和记录决定，不看「现在几点」：算漏响、重排闹钟时才会每次都得到同样的时刻。
 */
object WaterPlan {
    private const val MIN = 60_000L

    fun times(s: Settings, p: PrivateState, day: LocalDate, wake: LocalTime, sleep: LocalTime): List<Long> {
        val midnight = Time.at(day.plusDays(1), LocalTime.MIDNIGHT)
        val logs = Time.at(day, LocalTime.MIDNIGHT).let { from -> p.water.filter { it.t in from until midnight } }
        val drunk = logs.sumOf { it.ml }
        if (drunk >= s.waterGoalMl) return emptyList()
        val start = Time.at(day, wake)
        // 睡前 20 分钟起不再提醒；跨午夜的作息只排到当天 24 点（过了 0 点算新的一天）
        val end = minOf(Time.at(if (sleep > wake) day else day.plusDays(1), sleep) - 20 * MIN, midnight - MIN)
        val every = s.waterIntervalMin.coerceAtLeast(15)
        val base = if (s.waterSmart) maxOf(start, logs.maxOfOrNull { it.t } ?: start) else start
        val step = if (s.waterSmart) stepMin(every, s.waterGoalMl - drunk, s.cupMl, (end - base) / MIN) else every
        val qs = Time.parse(s.quietStart); val qe = Time.parse(s.quietEnd)
        val out = ArrayList<Long>()
        var t = base + step * MIN
        while (t < end && out.size < 96) {
            if (!(s.quietOn && Time.inWindow(Time.dateTimeOf(t).toLocalTime(), qs, qe))) out += t
            t += step * MIN
        }
        return out
    }

    /** 按进度时两次提醒隔多少分钟 */
    fun stepMin(every: Int, leftMl: Int, cupMl: Int, leftMin: Long): Int {
        val cup = cupMl.coerceAtLeast(50)
        val cups = ((leftMl + cup - 1) / cup).coerceAtLeast(1)
        val floor = minOf(every, maxOf(30, every * 6 / 10))
        return (leftMin / cups).coerceIn(floor.toLong(), every.toLong()).toInt()
    }
}
