package com.mengding.app.logic

import com.mengding.app.data.Meal
import com.mengding.app.data.MealLog
import com.mengding.app.data.PrivateState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 吃饭打卡记在那一餐的设定时间 */
class MealsTest {
    private val plan = listOf(Meal("早餐", "08:00"), Meal("午餐", "12:00"), Meal("晚餐", "18:00"))
    private val day = LocalDate.of(2026, 12, 31)
    private fun t(d: LocalDate, hm: String) = Time.at(d, hm)
    /** 在 now 这一刻从 App 里点一餐，记成了什么 */
    private fun tap(label: String, now: Long, p: PrivateState = PrivateState(), plan: List<Meal> = this.plan) =
        Meals.log(p, plan, label, Meals.dayFor(plan, label, now), now, "")!!.meals.last()

    @Test fun lateAndEarlyTapsUseTheSetTime() {
        for (hm in listOf("11:20", "12:00", "16:45", "23:59")) tap("午餐", t(day, hm)).let {
            assertEquals(hm, day.toString(), it.day); assertEquals(hm, t(day, "12:00"), it.t)
        }
    }

    @Test fun afterMidnightItIsYesterdaysMeal() {
        val next = day.plusDays(1)
        for (l in listOf("午餐", "晚餐")) assertEquals(l, day.toString(), tap(l, t(next, "00:30")).day)
        assertEquals(t(day, "18:00"), tap("晚餐", t(next, "00:30")).t)
        assertEquals("清早提前记早餐算今天", next.toString(), tap("早餐", t(next, "04:30")).day)
        assertEquals("5 点以后都算今天", next.toString(), tap("晚餐", t(next, "05:00")).day)
        assertEquals("设在凌晨的那一餐，过了点就是今天的", next.toString(), tap("夜宵", t(next, "01:00"), plan = plan + Meal("夜宵", "00:30")).day)
    }

    /** 通知拖过 0 点才点、点过「稍后提醒」，都归提醒说的那一天 */
    @Test fun remindersKeepTheirOwnDay() {
        val next = day.plusDays(1)
        assertEquals(day, Meals.dayOfDue(plan, "晚餐", t(day, "18:00")))
        assertEquals("稍后提醒跨过 0 点", day, Meals.dayOfDue(plan, "晚餐", t(next, "00:10")))
        assertEquals("刚把饭点往后改，还算当天", day, Meals.dayOfDue(plan, "晚餐", t(day, "17:30")))
        assertEquals("晚餐" to day, Meals.unpack(Meals.pack("晚餐", day)))
        assertEquals("名字里有竖线", "早|茶" to day, Meals.unpack(Meals.pack("早|茶", day)))
        assertEquals("旧版发出去的通知只有餐名", "晚餐" to null, Meals.unpack("晚餐"))
        val p = Meals.log(PrivateState(), plan, "晚餐", day, t(next, "00:30"), "")!!
        assertNull("今天的晚餐还没记", Meals.find(p, "晚餐", next)); assertEquals(t(day, "18:00"), Meals.find(p, "晚餐", day)!!.t)
    }

    @Test fun mealsWithoutASetTimeUseNow() {
        val now = t(day, "15:07")
        assertEquals(now, tap("加餐", now).t); assertEquals(day.toString(), tap("加餐", now).day)
        assertEquals("改了饭点按现在的设定", t(day, "13:00"), tap("午餐", now, plan = listOf(Meal("午餐", "13:00"))).t)
    }

    /** 重复打不多记一条：Actions.eat 见到 null 就直接返回，不会再发萌点 */
    @Test fun secondTapChangesNothing() {
        val now = t(day, "12:30")
        val p = Meals.log(PrivateState(), plan, "午餐", day, now, "面条")!!
        assertNull(Meals.log(p, plan, "午餐", day, now + 60_000, "米饭"))
        assertEquals("从首页再点还是同一天的同一餐", day, Meals.dayFor(plan, "午餐", now + 60_000))
    }

    @Test fun oldRecordsStayAsTheyWere() {
        val p = Json { ignoreUnknownKeys = true }.decodeFromString<PrivateState>("""{"meals":[{"day":"2026-12-30","label":"午餐","t":123456}]}""")
        assertEquals(MealLog("2026-12-30", "午餐", 123456, ""), p.meals.single())
        val q = Meals.log(p, plan, "晚餐", day, t(day, "20:00"), "")!!
        assertEquals("原来的记录不动", p.meals.single(), q.meals.first())
        val edited = Records.setMeal(q, day, "晚餐", t(day, "19:10"), "火锅")
        assertEquals("手动改过的以手动为准", t(day, "19:10"), Meals.find(edited, "晚餐", day)!!.t)
        assertEquals("没给内容就留着原来写的", "火锅", Meals.find(Records.setMeal(edited, day, "晚餐", 9L), "晚餐", day)!!.note)
    }

    @Test fun longPressMenuPicksTheNearestMeal() {
        assertEquals("午餐", Meals.nearest(plan, PrivateState(), t(day, "13:00")))
        assertEquals("0 点后是昨天的晚餐", "晚餐", Meals.nearest(plan, PrivateState(), t(day, "00:20")))
        var p = PrivateState(); plan.forEach { p = Meals.log(p, plan, it.label, day, t(day, "19:00"), "")!! }
        assertNull(Meals.nearest(plan, p, t(day, "20:00"))); assertTrue(p.meals.map { it.t } == p.meals.map { it.t }.sorted())
    }
}
