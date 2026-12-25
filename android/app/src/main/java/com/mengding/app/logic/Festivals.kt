package com.mengding.app.logic

import java.time.LocalDate

/**
 * 节日食物的半价日：节日当天和前后各一天。节日食物全年都能买，只有价格不一样。
 * 农历节日的公历日期写成表（2026–2040），表外的年份只是没有半价；冬至按公式算。
 */
object Festivals {
    private fun dates(vararg s: String) = s.map(LocalDate::parse).toSet()

    private val lantern = dates("2026-03-03", "2027-02-20", "2028-02-09", "2029-02-27", "2030-02-17", "2031-02-06", "2032-02-25", "2033-02-14",
        "2034-03-05", "2035-02-22", "2036-02-11", "2037-03-01", "2038-02-18", "2039-02-07", "2040-02-26")
    private val dragonBoat = dates("2026-06-19", "2027-06-09", "2028-05-28", "2029-06-16", "2030-06-05", "2031-06-24", "2032-06-12", "2033-06-01",
        "2034-06-20", "2035-06-10", "2036-05-30", "2037-06-18", "2038-06-07", "2039-05-27", "2040-06-14")
    private val midAutumn = dates("2026-09-25", "2027-09-15", "2028-10-03", "2029-09-22", "2030-09-12", "2031-10-01", "2032-09-19", "2033-09-08",
        "2034-09-27", "2035-09-16", "2036-10-04", "2037-09-24", "2038-09-13", "2039-10-02", "2040-09-20")

    /** 21 世纪的冬至：12 月 21 日或 22 日 */
    fun winterSolstice(year: Int): LocalDate {
        val y = year % 100
        return LocalDate.of(year, 12, Math.floor(y * 0.2422 + 21.94).toInt() - y / 4)
    }

    /** 这一天是什么节日（只认有节日食物的几个） */
    fun name(day: LocalDate): String? = when {
        day in lantern -> "元宵"
        day in dragonBoat -> "端午"
        day in midAutumn -> "中秋"
        day == winterSolstice(day.year) -> "冬至"
        day.monthValue == 12 && day.dayOfMonth == 25 -> "圣诞"
        else -> null
    }

    /** 过年：除夕是 0，初一到初六是 1～6，其他日子 null。元宵是正月十五，往回数就是初一 */
    fun springDay(day: LocalDate): Int? = (0..6).firstOrNull { day.plusDays(15L - it) in lantern }

    private val foods = mapOf("tangyuan" to setOf("元宵", "冬至"), "zongzi" to setOf("端午"), "mooncake" to setOf("中秋"), "gingerbread" to setOf("圣诞"))

    /** 这样食物今天是不是半价；是就返回节日名 */
    fun sale(food: String, day: LocalDate = Time.today()): String? {
        val mine = foods[food] ?: return null
        return listOf(day, day.minusDays(1), day.plusDays(1)).firstNotNullOfOrNull { d -> name(d)?.takeIf { it in mine } }
    }
}
