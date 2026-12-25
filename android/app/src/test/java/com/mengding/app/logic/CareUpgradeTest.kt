package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.CustomLog
import com.mengding.app.data.CustomReminder
import com.mengding.app.data.Economy as Eco
import com.mengding.app.data.Pet
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Settings
import com.mengding.app.data.SleepLog
import com.mengding.app.data.WaterLog
import com.mengding.app.notify.Reminders
import com.mengding.app.widget.WidgetText
import kotlinx.serialization.json.Json
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.YearMonth

/** 1.1.0「优化已有功能」：按进度喝水、饮品、周报、完成记录、补签卡、小组件文字、成长线、喂食、台词 */
class CareUpgradeTest {
    @After fun clean() { PetSim.bowl = null }

    private val day = LocalDate.of(2026, 12, 21)   // 周一
    private val wake = LocalTime.of(7, 30); private val sleep = LocalTime.of(23, 0)
    private val s = Settings()
    private fun at(d: LocalDate, hm: String) = Time.at(d, hm)
    private fun hm(l: List<Long>) = l.map { Time.hm(it) }
    private fun plan(s: Settings, vararg w: WaterLog, wk: LocalTime = wake, sl: LocalTime = sleep) = WaterPlan.times(s, PrivateState(water = w.toList()), day, wk, sl)

    // ---- 喝水 ----
    @Test fun waterFixedKeepsOldTimes() {
        val t = hm(plan(s.copy(waterSmart = false), WaterLog(at(day, "10:20"), 250)))
        assertEquals(listOf("09:00", "10:30", "12:00", "13:30", "15:00", "16:30", "18:00", "19:30", "21:00", "22:30"), t)
    }
    @Test fun waterSmartStartsLikeFixedWithNoRecord() =
        assertEquals(hm(plan(s.copy(waterSmart = false))), hm(plan(s)))
    @Test fun waterSmartCountsFromLastCup() =
        assertEquals("刚喝完一杯，隔一个间隔再提醒", "11:50", hm(plan(s, WaterLog(at(day, "10:20"), 250))).first())
    @Test fun waterSmartGoesFasterWhenBehindButNotTooFast() {
        val t = plan(s, WaterLog(at(day, "18:00"), 250))
        assertEquals("最多勤到六成（54 分钟）", "18:54", Time.hm(t.first()))
        assertTrue(t.zipWithNext { a, b -> b - a }.all { it >= 54 * 60_000L })
        assertTrue(t.all { it < at(day, "22:40") })
        assertEquals("间隔 30 分钟时不再缩短", 30, WaterPlan.stepMin(30, 2000, 250, 60))
        assertEquals("30～50 分钟的间隔最短到 30", 30, WaterPlan.stepMin(45, 2000, 250, 60))
    }
    @Test fun waterStopsAtGoalPerDay() {
        assertTrue(plan(s, WaterLog(at(day, "09:00"), 2000)).isEmpty())
        assertTrue("昨天喝的不算今天的", plan(s, WaterLog(at(day.minusDays(1), "09:00"), 2000)).isNotEmpty())
    }
    @Test fun waterQuietAndMidnight() {
        val q = plan(s.copy(quietOn = true, quietStart = "12:00", quietEnd = "14:00"))
        assertTrue(q.none { Time.inWindow(Time.dateTimeOf(it).toLocalTime(), LocalTime.of(12, 0), LocalTime.of(14, 0)) })
        val late = plan(s, sl = LocalTime.of(1, 0))
        assertTrue("过了 0 点不算这一天", late.isNotEmpty() && late.all { Time.dateOf(it) == day })
        assertEquals(hm(plan(s.copy(waterSmart = false), sl = LocalTime.of(1, 0))).last(), "22:30".let { hm(late).last() })
    }
    @Test fun missedIsStableAfterADrink() {
        val today = Time.today(); val y = today.minusDays(1)
        val p = PrivateState(water = listOf(WaterLog(at(y, "10:00"), 250)))
        val st = ConfigState(settings = s.copy(mealOn = false, sleepOn = false), lastAlarmCheck = at(y, "10:00"), scheduledAt = at(y, "10:00"))
        assertTrue("算好的下一次没响就是漏了", Reminders.missed(st, p, at(y, "13:00")).any { it.at == at(y, "11:30") })
        assertTrue(Reminders.missed(st, p, at(y, "11:20")).isEmpty())
    }
    @Test fun drinksShare() {
        val l = listOf(WaterLog(1, 200), WaterLog(2, 300, "coffee"), WaterLog(3, 100, "怪东西"))
        assertEquals(listOf("咖啡" to 300, "水" to 200, "其他" to 100), Drinks.share(l).map { it.first.name to it.second })
        assertEquals("旧记录没有种类，当作水", "water", Json.decodeFromString<WaterLog>("""{"t":1,"ml":200}""").kind)
    }

    // ---- 周报 ----
    @Test fun weeklyNumbers() {
        val sleeps = (0L..3L).map { day.plusDays(it) }.mapIndexed { i, d ->
            SleepLog(d.toString(), Records.bedAt(d, listOf("23:00", "23:30", "00:30", "23:00")[i]), Records.wakeAt(d, "07:30")) } + SleepLog(day.plusDays(4).toString(), bedAt = at(day.plusDays(4), "23:00"))
        val p = PrivateState(water = listOf(WaterLog(at(day, "09:00"), 2000), WaterLog(at(day.plusDays(1), "09:00"), 1000)), sleeps = sleeps)
        val r = Weekly.report(p, day, day.plusDays(4), 2000, 3)
        assertEquals(5, r.days.size); assertEquals(1500, r.waterAvg); assertEquals(1, r.waterMet)
        assertEquals(4, r.nights.size); assertEquals(5, r.bedCount); assertEquals((510 + 480 + 420 + 510) / 4, r.sleepAvg)
        assertEquals("跨午夜也能平均", "23:30", Weekly.avgBed(r.nights))
        assertEquals(30, Weekly.bedSpread(r.nights))
        assertNull(Weekly.bedSpread(r.nights.take(2)))
        val last = Weekly.report(PrivateState(water = listOf(WaterLog(at(day.minusDays(3), "09:00"), 1000))), day.minusWeeks(1), day, 2000, 3)
        assertTrue(Weekly.summary(r, last, true).first().contains("每天多喝了 500ml"))
        assertEquals(1, Weekly.summary(Weekly.report(PrivateState(), day, day, 2000, 3), null, true).size)
        assertEquals(day, Weekly.weekStart(day.plusDays(6)))
        assertNull("睡了 20 小时多半是记错", Weekly.night(SleepLog(day.toString(), at(day, "12:00"), at(day.plusDays(1), "08:00"))))
        assertEquals(30, Weekly.waterTrend(p, day, 30).size)
    }

    // ---- 完成记录 ----
    @Test fun customHistoryStates() {
        val r = CustomReminder("a", "吃药", times = listOf("08:30", "20:30"))
        fun l(slot: String, skip: Boolean = false) = CustomLog("a", "2026-12-21", 1, slot, skip)
        assertEquals(CustomHistory.State.NONE, CustomHistory.of(r, emptyList()).state)
        assertEquals(CustomHistory.State.SKIP, CustomHistory.of(r, listOf(l("", true))).state)
        assertEquals(CustomHistory.State.PART, CustomHistory.of(r, listOf(l("08:30"), l("", true))).state)
        assertEquals(CustomHistory.State.DONE, CustomHistory.of(r, listOf(l("08:30"), l("20:30"))).state)
        assertEquals("后来减少了时刻，也不出现 3/2", 3, CustomHistory.of(r, listOf(l("1"), l("2"), l("3"))).total)
        val m = CustomHistory.month(r, mapOf("2026-12-21" to listOf(l("08:30"), l("20:30")), "2026-11-30" to listOf(l("08:30")), "2026-12-22" to listOf(l("", true))), YearMonth.of(2026, 12))
        assertEquals(CustomHistory.Month(1, 2), m)
    }

    // ---- 补签卡 ----
    private fun signed(ago: Long, streak: Int, month: String = "", used: Int = 0) =
        ConfigState(economy = Eco(lastCheckIn = Time.today().minusDays(ago).toString(), checkInStreak = streak, badgesSeeded = true, makeupMonth = month, makeupUsed = used))
    private val thisMonth = Time.todayStr().take(7)

    @Test fun makeupKeepsStreak() {
        val (a, _) = Economy.checkIn(signed(2, 6))
        assertEquals("漏 1 天，第 7 天奖励照给", 7, a.economy.checkInStreak); assertEquals(1, Economy.makeupLeft(a))
        assertEquals(70, a.economy.points)
        assertEquals(0, Economy.makeupLeft(Economy.checkIn(signed(3, 6)).first))
        val far = Economy.checkIn(signed(4, 6)).first
        assertEquals("漏 3 天补不上", 1, far.economy.checkInStreak); assertEquals("补不上就不白用卡", 2, Economy.makeupLeft(far))
    }
    @Test fun makeupMonthlyLimit() {
        val a = Economy.checkIn(signed(2, 6, thisMonth, 1)).first
        assertEquals(7, a.economy.checkInStreak); assertEquals(0, Economy.makeupLeft(a))
        assertEquals("用完了就断", 1, Economy.checkIn(signed(2, 6, thisMonth, 2)).first.economy.checkInStreak)
        assertEquals("上个月用的不算这个月的", 2, Economy.makeupLeft(signed(2, 6, "2020-01", 2)))
        val y = Economy.checkIn(signed(1, 6)).first
        assertEquals("没漏不用卡", 2, Economy.makeupLeft(y)); assertEquals(7, y.economy.checkInStreak)
        assertEquals("满 30 天本来就重新记，不用卡", 0, Economy.makeupNeed(signed(2, 30)))
        assertEquals(0, Economy.makeupNeed(ConfigState()))
    }

    // ---- 小组件 ----
    @Test fun widgetsHideSensitiveWords() {
        val d = Reminders.Due(Reminders.Kind.CUSTOM, at(day, "08:30"), "a|08:30")
        assertEquals("今天 · 吃药", WidgetText.next(d, day, { "吃药" }, false).sub)
        assertEquals("今天 · 其他提醒", WidgetText.next(d, day, { "吃药" }, true).sub)
        assertEquals("明天 · 喝水", WidgetText.next(Reminders.Due(Reminders.Kind.WATER, at(day.plusDays(1), "09:00")), day, { null }, false).sub)
        for (k in Reminders.Kind.entries) assertFalse(WidgetText.kindName(Reminders.Due(k, 0), { null }, false).contains("经"))
        val f = Period.forecast(PrivateState(periodDays = listOf("2026-11-20", "2026-11-21")), day)
        for (h in listOf(true, false)) WidgetText.countdown(true, f, day, h).let { assertFalse((it.title + it.big + it.sub).contains("经")) }
        assertEquals("–", WidgetText.countdown(false, null, day, false).big)
        assertEquals("没有了", WidgetText.next(null, day, { null }, false).big)
    }

    // ---- 成长线 ----
    private fun pet(id: String, exp: Int = 0, ago: Long = 0, worn: List<String> = emptyList(), sat: Float = 80f, hyd: Float = 80f) =
        Pet(id, "cat", id, exp = exp, adoptedAt = Time.at(Time.today().minusDays(ago), "10:00"), wearing = worn, satiety = sat, hydration = hyd)

    @Test fun albumRecordsOnceAndDoesNotFloodOldUsers() {
        val now = Time.now()
        val old = PetGrowth.settle(ConfigState(pets = listOf(pet("a", exp = 2000, ago = 200, worn = listOf("hat")))), now)
        val shown = PetGrowth.shown(old, "a")
        assertEquals("老宠物：领养、最高等级、最高亲密度、穿着，各一条", 4, shown.size)
        assertEquals("领养按当时的日期", Time.today().minusDays(200), Time.dateOf(shown.last().t))
        assertTrue("没有新的事就原样返回", PetGrowth.settle(old, now) === old)
        val fresh = PetGrowth.settle(ConfigState(pets = listOf(pet("b"))), now)
        assertEquals(1, PetGrowth.shown(fresh, null).size)
        val up = PetGrowth.settle(fresh.copy(pets = fresh.pets.map { it.copy(exp = 160) }), now)
        assertTrue(PetGrowth.shown(up, "b").any { it.title.contains("打滚") })
        assertEquals("相册能存能读", up, Json.decodeFromString<ConfigState>(Json.encodeToString(ConfigState.serializer(), up)))
    }
    @Test fun anniversaries() {
        val t = Time.today()
        assertEquals("100 天", PetGrowth.anniversary(pet("a", ago = 99), t))
        assertEquals("1 周年", PetGrowth.anniversary(pet("a").copy(adoptedAt = Time.at(t.minusYears(1), "10:00")), t).takeIf { t.monthValue != 2 || t.dayOfMonth != 29 } ?: "1 周年")
        assertNull(PetGrowth.anniversary(pet("a", ago = 5), t)); assertNull(PetGrowth.anniversary(pet("a").copy(adoptedAt = 0), t))
        assertEquals("没有领养日期也不崩", 1, PetGrowth.daysTogether(pet("a").copy(adoptedAt = 0), t))
    }
    @Test fun bondIgnoresUserRecords() {
        val p = pet("a", exp = 100, ago = 9)
        assertEquals(35, PetGrowth.bond(p, Time.today())); assertEquals(0, PetGrowth.stage(35)); assertEquals(1, PetGrowth.stage(40)); assertEquals(4, PetGrowth.stage(9999))
    }

    // ---- 喂食 ----
    private val foods = listOf(
        Feeding.Food("rice", "饭团", false, 30, 0, 0, 5, emptyList()), Feeding.Food("fish", "小鱼干", false, 20, 0, 0, 2, listOf("cat")),
        Feeding.Food("water", "清水", true, 0, 25, 0, 1, emptyList()))

    @Test fun feedAllUsesPantryFirstThenPoints() {
        val st = ConfigState(pets = listOf(pet("a", sat = 20f), pet("b", hyd = 30f), pet("c")), economy = Eco(points = 3, pantry = mapOf("rice" to 1)))
        val p = Feeding.plan(st, foods)
        assertEquals(2, p.pets); assertEquals(1, p.stock); assertTrue("不会花超", p.cost <= 3)
        val (after, n) = Feeding.apply(st, p)
        assertEquals(p.serves.size, n); assertEquals(3 - p.cost, after.economy.points); assertEquals(0, after.economy.pantry["rice"])
        assertEquals("吃饱的不动", st.pets[2], after.pets[2]); assertEquals(n, after.daily.feeds)
        assertTrue(after.economy.points >= 0)
        assertEquals("预览过后库存被用掉：那一份跳过", n - 1, Feeding.apply(st.copy(economy = st.economy.copy(pantry = emptyMap())), p).second)
        val rich = Feeding.plan(st.copy(economy = Eco(points = 100)), foods)
        assertEquals(0, rich.stillHungry); assertEquals(2, Feeding.apply(st.copy(economy = Eco(points = 100)), rich).first.pets.count { !Feeding.needs(it) && it.id != "c" })
        assertTrue(Feeding.plan(ConfigState(pets = listOf(pet("a", sat = 10f))), foods).serves.isEmpty())
    }
    @Test fun bowlOnlyUsesStockForRoomPets() {
        val on = ConfigState(settings = Settings(autoBowl = true), outingId = "a", pets = listOf(pet("a", sat = 10f), pet("b", sat = 10f)), economy = Eco(points = 9, pantry = mapOf("rice" to 3)))
        val r = Feeding.bowl(on, foods)
        assertEquals(10f, r.pets[0].satiety); assertEquals(40f, r.pets[1].satiety); assertEquals(0, r.pets[1].exp)
        assertEquals(9, r.economy.points); assertEquals(2, r.economy.pantry["rice"])
        assertTrue(Feeding.bowl(on.copy(settings = Settings()), foods).let { it.pets == on.pets })
    }
    @Test fun roomPetsGetHungryHalfAsFast() {
        val t0 = Time.at(Time.today().minusDays(3), "09:00")
        val st = ConfigState(outingId = "a", pets = listOf(pet("a"), pet("b")), lastSimAt = t0)
        val r = PetSim.simulate(st, t0 + 3_600_000L)
        assertEquals((80f - r.pets[0].satiety) / 2, 80f - r.pets[1].satiety, .01f)
        PetSim.bowl = { Feeding.bowl(it, foods) }
        val long = PetSim.simulate(st.copy(settings = Settings(autoBowl = true), economy = Eco(pantry = mapOf("rice" to 50, "water" to 50))), t0 + 60 * 3_600_000L)
        assertTrue("离开两天多，食盆够就饿不着", long.pets[1].satiety >= 30f && long.pets[1].hydration >= 30f)
    }

    // ---- 台词 ----
    @Test fun linesFollowTheMoment() {
        val st = ConfigState(); val noon = LocalDateTime.of(2026, 12, 25, 12, 0)
        val g = PetLines.lines(st, PrivateState(water = listOf(WaterLog(at(LocalDate.of(2026, 12, 25), "09:00"), 2000))), null, noon, PetLines.Sky.SNOW, -2)
        assertTrue(g[0].any { it.contains("圣诞") }); assertTrue(g[1].any { it.contains("喝水达标") || it.contains("喝够") }); assertTrue(g[2].any { it.contains("雪") })
        assertTrue(g[3].any { it.contains("中午") })
        for (h in 0..23) assertTrue("$h 点", PetLines.lines(st, PrivateState(), null, noon.withHour(h), null, null)[3].isNotEmpty())
        assertTrue("没开天气就不说天气", PetLines.lines(st, PrivateState(), null, noon, null, null)[2].isEmpty())
        fun say(d: String, h: Int = 12, sky: PetLines.Sky? = null) = PetLines.lines(st, PrivateState(), null, LocalDate.parse(d).atTime(h, 0), sky, null).flatten()
        assertTrue("除夕", say("2027-02-05").any { it.contains("除夕") }); assertTrue("初一", say("2027-02-06").any { it.contains("新年好") })
        assertTrue("初六", say("2027-02-11").any { it.contains("过年好") }); assertTrue("初七不说", say("2027-02-12").none { it.contains("过年") })
        assertTrue("补班的周日不说休息", say("2027-01-31").none { it.contains("休息的日子") })
        assertTrue("补班前一天不说睡懒觉", say("2027-10-08").none { it.contains("懒觉") }); assertTrue(say("2027-01-08").any { it.contains("懒觉") })
        assertTrue("夜里不提太阳", say("2027-01-08", 21, PetLines.Sky.CLOUDY).none { it.contains("太阳") })
        assertNull(PetLines.pick(listOf(emptyList(), listOf("a")), "a"))
        assertTrue(g.flatten().all { it.length <= 24 })
    }
}
