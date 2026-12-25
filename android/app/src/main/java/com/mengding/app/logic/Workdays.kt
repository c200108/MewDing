package com.mengding.app.logic

import java.time.LocalDate

/**
 * 工作日 / 休息日：按国务院办公厅公布的放假和调休安排算，表里没有的年份按周一到周五。
 * 每年 11 月左右公布下一年的安排，发版时在这里补上新的一年。
 */
object Workdays {
    /** 已经有安排表的年份 */
    val years = setOf(2027)

    /** 放假的日子（含连着的周末） */
    private val off: Set<LocalDate> = buildSet {
        fun days(from: String, to: String = from) {
            var d = LocalDate.parse(from); val end = LocalDate.parse(to)
            while (!d.isAfter(end)) { add(d); d = d.plusDays(1) }
        }
        // 2027 年：国办发明电〔2026〕10 号
        days("2027-01-01", "2027-01-03")   // 元旦
        days("2027-02-05", "2027-02-13")   // 春节
        days("2027-04-03", "2027-04-05")   // 清明
        days("2027-05-01", "2027-05-05")   // 劳动节
        days("2027-06-09")                 // 端午
        days("2027-09-15")                 // 中秋
        days("2027-10-01", "2027-10-07")   // 国庆
    }

    /** 周末要上班的日子 */
    private val work: Set<LocalDate> =
        listOf("2027-01-31", "2027-02-14", "2027-05-08", "2027-09-26", "2027-10-09").map(LocalDate::parse).toSet()

    fun isWorkday(day: LocalDate): Boolean = when (day) {
        in work -> true
        in off -> false
        else -> day.dayOfWeek.value <= 5
    }
}
