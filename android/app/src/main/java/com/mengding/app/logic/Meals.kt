package com.mengding.app.logic

import com.mengding.app.data.Meal
import com.mengding.app.data.MealLog
import com.mengding.app.data.PrivateState
import java.time.Duration
import java.time.LocalDate

/**
 * 吃饭打卡记在哪一天、几点（1.4.3）：不管早点晚点、从哪里打，都记在那一餐当天的设定时间，忘了一会儿再点也不会记错。
 * 取的是打卡那一刻的设定，以后改了饭点，已有的记录不变。都是纯函数，单测覆盖。
 */
object Meals {
    /** 凌晨这个点以前，还算前一天没过完（和睡觉打卡一样） */
    private const val NIGHT_END = 5
    /** 凌晨点一顿还要这么多小时以上才到的饭，说的是昨天那顿 */
    private const val FAR = 4L

    fun time(plan: List<Meal>, label: String): String? = plan.firstOrNull { it.label == label }?.time

    /** 记成几点；这一餐没有设定时间（改过名字、删掉了）就记现在 */
    fun at(plan: List<Meal>, label: String, day: LocalDate, now: Long): Long = time(plan, label)?.let { Time.at(day, it) } ?: now

    /** 在 App 里点一餐，说的是哪一天的 */
    fun dayFor(plan: List<Meal>, label: String, now: Long): LocalDate {
        val t = Time.dateTimeOf(now); val today = t.toLocalDate()
        val at = time(plan, label) ?: return today
        return if (t.hour < NIGHT_END && Time.at(today, at) - now >= FAR * 3_600_000L) today.minusDays(1) else today
    }

    /** 一条提醒说的是哪一天的饭：点过「稍后提醒」、拖过了 0 点，也还是原来那天。
     *  饭点比提醒晚 12 小时以上，才是拖过了 0 点；只晚一点是刚改过饭点，还算当天 */
    fun dayOfDue(plan: List<Meal>, label: String, dueAt: Long): LocalDate {
        val t = Time.dateTimeOf(dueAt)
        val at = time(plan, label) ?: return t.toLocalDate()
        return if (Duration.between(t.toLocalTime(), Time.parse(at)).toHours() >= 12) t.toLocalDate().minusDays(1) else t.toLocalDate()
    }

    /** 通知按钮上带的字：餐名和哪一天。旧版发出去的通知只有餐名 */
    fun pack(label: String, day: LocalDate) = "$label|$day"
    fun unpack(s: String): Pair<String, LocalDate?> {
        val day = runCatching { LocalDate.parse(s.substringAfterLast('|', "")) }.getOrNull() ?: return s to null
        return s.substringBeforeLast('|') to day
    }

    fun find(p: PrivateState, label: String, day: LocalDate): MealLog? = p.meals.firstOrNull { it.day == day.toString() && it.label == label }

    /** 离现在最近、还没记的一餐 */
    fun nearest(plan: List<Meal>, p: PrivateState, now: Long): String? = plan
        .map { it.label to dayFor(plan, it.label, now) }
        .filter { (l, d) -> find(p, l, d) == null }
        .minByOrNull { (l, d) -> Duration.ofMillis(at(plan, l, d, now) - now).abs() }?.first

    /** 打卡；这一餐那天已经记过就返回 null，什么都不变 */
    fun log(p: PrivateState, plan: List<Meal>, label: String, day: LocalDate, now: Long, note: String): PrivateState? =
        if (find(p, label, day) != null) null
        else p.copy(meals = (p.meals + MealLog(day.toString(), label, at(plan, label, day, now), note)).takeLast(3000))
}
