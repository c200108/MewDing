package com.mengding.app.logic

import com.mengding.app.data.PrivateState
import com.mengding.app.data.SleepLog
import java.time.LocalDate
import java.time.temporal.TemporalAdjusters
import kotlin.math.abs
import kotlin.math.roundToInt

/** 趋势和周报的纯计算。只把记录摆出来，不打分、不下健康结论 */
object Weekly {
    data class Night(val day: LocalDate, val bedAt: Long, val wakeAt: Long) {
        val minutes: Int get() = ((wakeAt - bedAt) / 60_000L).toInt()
    }

    data class Report(
        val start: LocalDate,
        /** 这一周已经过去的天（含今天），没到的日子不算 */
        val days: List<LocalDate>,
        /** 每天喝了多少，和 days 对应 */
        val water: List<Int>,
        val waterMet: Int,
        val nights: List<Night>,
        /** 有睡觉时间的晚上数（可能没记起床） */
        val bedCount: Int,
        val meals: Int, val mealPlan: Int,
        val customs: Int,
        val drinks: List<Pair<Drinks.Kind, Int>>,
    ) {
        val waterAvg: Int get() = recordedWater.let { if (it.isEmpty()) 0 else it.sum() / it.size }
        /** 记过水的天；没记的那天多半是忘了，不拿来拉低平均 */
        val recordedWater: List<Int> get() = water.filter { it > 0 }
        val sleepAvg: Int get() = if (nights.isEmpty()) 0 else nights.sumOf { it.minutes } / nights.size
        val empty: Boolean get() = recordedWater.isEmpty() && bedCount == 0 && meals == 0 && customs == 0
    }

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(java.time.DayOfWeek.MONDAY))

    /** 睡和起都记了、而且时长说得通（1～16 小时）的一晚 */
    fun night(s: SleepLog): Night? {
        val bed = s.bedAt ?: return null
        val wake = s.wakeAt ?: return null
        val day = runCatching { LocalDate.parse(s.day) }.getOrNull() ?: return null
        return Night(day, bed, wake).takeIf { it.minutes in 60..960 }
    }

    fun waterByDay(p: PrivateState): Map<LocalDate, Int> = p.water.groupBy { Time.dateOf(it.t) }.mapValues { (_, l) -> l.sumOf { it.ml } }

    /** 最近 n 天（到 last 为止）每天喝了多少 */
    fun waterTrend(p: PrivateState, last: LocalDate, n: Int): List<Pair<LocalDate, Int>> {
        val by = waterByDay(p)
        return (n - 1 downTo 0).map { last.minusDays(it.toLong()) }.map { it to (by[it] ?: 0) }
    }

    fun report(p: PrivateState, start: LocalDate, today: LocalDate, goal: Int, mealsPerDay: Int): Report {
        val days = (0L..6L).map { start.plusDays(it) }.filter { !it.isAfter(today) }
        val keys = days.map { it.toString() }.toSet()
        val by = waterByDay(p)
        val water = days.map { by[it] ?: 0 }
        val sleeps = p.sleeps.filter { it.day in keys }.sortedBy { it.day }
        return Report(
            start, days, water, water.count { it >= goal }, sleeps.mapNotNull { night(it) }, sleeps.count { it.bedAt != null },
            p.meals.filter { it.day in keys }.distinctBy { it.day to it.label }.size, mealsPerDay * days.size,
            p.customLog.count { it.day in keys && !it.skipped },
            Drinks.share(p.water.filter { Time.dateOf(it.t) in days }),
        )
    }

    /** 从中午 12 点算起的分钟数：晚上和凌晨的入睡时间放在同一条线上比 */
    fun fromNoon(ms: Long): Int {
        val t = Time.dateTimeOf(ms).toLocalTime()
        return (t.hour * 60 + t.minute + 720) % 1440
    }

    /** 入睡时间平均前后差多少分钟；少于 3 晚看不出规律，返回 null */
    fun bedSpread(nights: List<Night>): Int? {
        if (nights.size < 3) return null
        val m = nights.map { fromNoon(it.bedAt) }.sorted()
        val mid = m[m.size / 2]
        return m.map { abs(it - mid) }.average().roundToInt()
    }

    /** 平均几点睡，"23:10"；没有返回 null */
    fun avgBed(nights: List<Night>): String? {
        if (nights.isEmpty()) return null
        val m = (nights.map { fromNoon(it.bedAt) }.average().roundToInt() + 720) % 1440
        return "%02d:%02d".format(m / 60, m % 60)
    }

    fun hours(min: Int): String = if (min % 60 == 0) tr("{0} 小时", min / 60) else tr("{0} 小时 {1} 分", min / 60, min % 60)

    /** 宠物讲的一段小结。last = 上一周，没记录就不比 */
    fun summary(r: Report, last: Report?, thisWeek: Boolean): List<String> {
        val w = if (thisWeek) tr("这周") else tr("那周")
        if (r.empty) return listOf(if (thisWeek) tr("这周还没有记录呢，记一杯水，我就能帮你画出来啦。") else tr("那周没有留下记录。"))
        val out = ArrayList<String>()
        if (r.recordedWater.isNotEmpty()) {
            // 今天还没过完，有别的日子可算时先不算进平均，免得看着像少喝了
            val whole = if (thisWeek) r.water.dropLast(1).filter { it > 0 }.ifEmpty { r.recordedWater } else r.recordedWater
            val avg = whole.sum() / whole.size
            val diff = last?.takeIf { it.recordedWater.isNotEmpty() }?.let { avg - it.waterAvg }
            out += tr("{0}记了 {1} 天喝水，平均一天 {2}ml，{3}", w, r.recordedWater.size, avg, if (r.waterMet > 0) tr("有 {0} 天到了目标", r.waterMet) else tr("还没有哪天到目标")) + when {
                diff == null || abs(diff) < 50 -> tr("。")
                diff > 0 -> tr("，比前一周每天多喝了 {0}ml。", diff)
                else -> tr("，比前一周每天少了 {0}ml。", -diff)
            }
        }
        if (r.nights.isNotEmpty()) {
            val spread = bedSpread(r.nights)
            out += tr("有 {0} 晚记全了，平均睡 {1}，大约 {2} 睡", r.nights.size, hours(r.sleepAvg), avgBed(r.nights)) + when {
                spread == null -> tr("。")
                spread <= 30 -> tr("，每晚睡觉的时间都差不多。")
                else -> tr("，睡觉时间前后差 {0} 分钟左右。", spread)
            }
        } else if (r.bedCount > 0) out += tr("记了 {0} 晚睡觉，早上再补一下起床时间，就能算出睡了多久。", r.bedCount)
        if (r.meals > 0) out += tr("吃饭记了 {0} 餐。", r.meals)
        if (r.customs > 0) out += tr("其他提醒完成了 {0} 次。", r.customs)
        out += when {
            r.waterMet >= 5 -> tr("{0}有在好好照顾自己，我都看到啦！", w)
            !thisWeek -> tr("这些我都替你记着呢。")
            else -> tr("慢慢来，我一直陪着你。")
        }
        return out
    }
}
