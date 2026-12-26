package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import java.time.LocalDate

/** 今天是什么特别的日子：首页画框换装饰、宠物说一句祝福、送限定服装。只用本机的生日和领养日期 */
object Festive {
    /** art：画框装饰的名字（assets/fest），null = 只说祝福 */
    class Day(val key: String, val title: String, val art: String? = key)

    fun of(st: ConfigState, day: LocalDate = Time.today()): Day? {
        if (birthday(st.profile.birthday, day)) return Day("birthday", st.profile.nickname.ifBlank { null }?.let { tr("{0}，生日快乐！", it) } ?: tr("生日快乐！"))
        // 撞在同一天时：生日、领养纪念日、别的节日
        st.pets.firstNotNullOfOrNull { p -> PetGrowth.anniversary(p, day)?.let { p.name to it } }
            ?.let { (name, how) -> return Day("adopt", tr("和{0}在一起 {1}", name, how), "adoption") }
        if (Festivals.springDay(day) != null) return Day("spring", tr("春节快乐"))
        when (Festivals.name(day)) {
            "元宵" -> return Day("lantern", tr("元宵节快乐"))
            "端午" -> return Day("dragonboat", tr("端午安康"), "dragon")
            "中秋" -> return Day("midautumn", tr("中秋快乐"))
            "冬至" -> return Day("solstice", tr("冬至快乐"))
            "圣诞" -> return Day("christmas", tr("圣诞快乐"), "xmas")
        }
        if (day.monthValue == 1 && day.dayOfMonth == 1) return Day("newyear", tr("新年快乐"))
        if (day.monthValue == 10 && day.dayOfMonth in 1..7) return Day("national", tr("国庆快乐"))
        return null
    }

    /** 2 月 29 日出生的，平年在 2 月 28 日过 */
    fun birthday(birth: String?, day: LocalDate): Boolean {
        val b = runCatching { LocalDate.parse(birth) }.getOrNull() ?: return false
        return b.monthValue == day.monthValue && b.dayOfMonth == day.dayOfMonth ||
            b.monthValue == 2 && b.dayOfMonth == 29 && !day.isLeapYear && day.monthValue == 2 && day.dayOfMonth == 28
    }

    /** 节日期间免费领；过了就不再送，领到的一直留着 */
    fun claim(st: ConfigState, outfit: String, festival: String?, day: LocalDate = Time.today()): ConfigState =
        if (festival == null || of(st, day)?.key != festival || outfit in st.economy.ownedOutfits) st
        else st.copy(economy = st.economy.copy(ownedOutfits = st.economy.ownedOutfits + outfit))
}
