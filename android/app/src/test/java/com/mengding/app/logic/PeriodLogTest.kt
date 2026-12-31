package com.mengding.app.logic

import com.mengding.app.data.DayNote
import com.mengding.app.data.PrivateState
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class PeriodLogTest {
    private val today = LocalDate.of(2026, 12, 20)
    private val json = Json { ignoreUnknownKeys = true; encodeDefaults = true }

    /** 每次经期：开始日、几天 */
    private fun priv(vararg c: Pair<LocalDate, Int>) = PrivateState(periodDays = c.flatMap { (s, n) -> (0L until n).map { s.plusDays(it).toString() } })
    private fun ago(d: Long): LocalDate = today.minusDays(d)
    private val regular = priv(ago(66) to 5, ago(38) to 5, ago(10) to 5)

    // ---------------- 旧记录 ----------------

    @Test fun oldWordsBecomeCodes() {
        val n = PeriodLog.upgrade(DayNote("2026-12-01", moods = listOf("开心", "Low", "Happy"), symptoms = listOf("Back ache", "食欲大", "手脚冰凉")))
        assertEquals(listOf("happy", "low"), n.moods)
        assertEquals("认不出的原样留着", listOf("backache", "appetite", "手脚冰凉"), n.symptoms)
        assertEquals("再换一次不变", n, PeriodLog.upgrade(n))
        assertEquals("手脚冰凉", PeriodLog.nameOf(PeriodLog.symptoms, "手脚冰凉"))
        assertEquals("腰酸", PeriodLog.nameOf(PeriodLog.symptoms, "backache"))
    }

    @Test fun oldEnglishWordsMatchTheTranslationFile() {
        val en = java.io.File("src/main/assets/i18n/en.json").readText()
        (PeriodLog.moods + PeriodLog.symptoms).forEach { t ->
            assertTrue(t.key, Regex("\"${t.old[0]}\"\\s*:\\s*\"${t.old[1]}\"").containsMatchIn(en))
        }
    }

    @Test fun oldZeroPainMeansNotFilled() {
        assertNull(PeriodLog.pain(PeriodLog.upgrade(DayNote("2026-12-01"))))
        assertEquals(2, PeriodLog.pain(PeriodLog.upgrade(DayNote("2026-12-01", pain = 2))))
        val none = PeriodLog.setPain(DayNote("2026-12-01"), 0)
        assertEquals(0, PeriodLog.pain(none)); assertEquals("明确选了不痛，不会再变回没填", 0, PeriodLog.pain(PeriodLog.upgrade(none)))
        assertNull(PeriodLog.pain(PeriodLog.setPain(none, null)))
    }

    @Test fun oldSaveOpens() {
        val old = """{"periodDays":["2026-12-01"],"notes":[{"day":"2026-12-01","flow":2,"pain":0,"moods":["平静"],"symptoms":[]}]}"""
        val p = PeriodLog.upgrade(json.decodeFromString(PrivateState.serializer(), old))
        assertEquals(PeriodLog.NORMAL, p.periodState); assertEquals(listOf("calm"), p.notes[0].moods)
        assertNull(p.notes[0].temp); assertEquals("", p.notes[0].memo)
        assertSame("没有要换的就原样返回", p, PeriodLog.upgrade(p))
    }

    // ---------------- 现在和往后 ----------------

    @Test fun cycleDayAndLastStart() {
        assertEquals(11, PeriodLog.cycleDay(regular, today)); assertEquals(1, PeriodLog.cycleDay(regular, ago(10)))
        assertEquals(ago(10), PeriodLog.lastStart(regular, today))
        assertEquals("看以前的日子用那时候的周期", 28, PeriodLog.cycleDay(regular, ago(11)))
        assertNull(PeriodLog.cycleDay(PrivateState(), today)); assertNull(PeriodLog.lastStart(PrivateState(), today))
        assertNull("太久没记", PeriodLog.cycleDay(regular, today.plusDays(80)))
    }

    @Test fun threeComingPeriods() {
        val c = PeriodLog.coming(regular, today)
        assertEquals(listOf(18L, 46L, 74L).map { today.plusDays(it) }, c.map { it.start })
        assertEquals(c[0].start.plusDays(4), c[0].end)
        assertEquals(c[1].start.minusDays(14), c[1].ovulation)
        assertEquals(c[1].ovulation.minusDays(5), c[1].fertileFrom); assertEquals(c[1].ovulation.plusDays(1), c[1].fertileTo)
        assertTrue(PeriodLog.coming(PrivateState(), today).isEmpty())
    }

    @Test fun pausedStatesPredictNothingButStillRecord() {
        for (s in listOf(PeriodLog.PREGNANT, PeriodLog.REST)) {
            val p = regular.copy(periodState = s)
            assertFalse(PeriodLog.active(p)); assertNull(PeriodLog.forecast(p, today).nextStart); assertNull(PeriodLog.forecast(p, today).ovulation)
            assertTrue(PeriodLog.coming(p, today).isEmpty()); assertNull(PeriodLog.cycleDay(p, today))
            assertEquals("末次月经照样有", ago(10), PeriodLog.lastStart(p, today))
            val m = PeriodLog.mark(p, today)
            assertEquals("只标这一天，不补", p.periodDays + today.toString(), m.periodDays)
            assertNotNull("标了今天就算在经期里", PeriodLog.forecast(m, today).current)
        }
        assertTrue("认不出的状态当正常", PeriodLog.active(regular.copy(periodState = "later")))
    }

    // ---------------- 历史 ----------------

    @Test fun historyListsLengths() {
        val p = priv(ago(200) to 4, ago(100) to 5, ago(70) to 5, ago(44) to 6, ago(10) to 5)      // 间隔 100、30、26、34
        val h = PeriodLog.history(p, today)
        assertEquals(listOf(100, 30, 26, 34), h.list.map { it.length }); assertEquals(listOf(4, 5, 5, 6), h.list.map { it.periodDays })
        assertEquals("漏记的列出来但不算平均", listOf(false, true, true, true), h.list.map { it.counted })
        assertEquals(30, h.average); assertEquals(34, h.longest); assertEquals(26, h.shortest)
        assertNull(PeriodLog.history(priv(ago(10) to 5), today).average)
    }

    @Test fun historyKeepsLastTwelve() {
        val p = priv(*(0L..15L).map { ago(28 * it) to 5 }.toTypedArray())
        assertEquals(12, PeriodLog.history(p, today).list.size)
        assertEquals(ago(28), PeriodLog.history(p, today).list.last().start)
    }

    // ---------------- 体温 ----------------

    @Test fun temperatures() {
        val p = PrivateState(notes = listOf(DayNote("2026-12-05", temp = 36.7), DayNote("2026-12-03", temp = 36.4), DayNote("2026-12-04"), DayNote("2026-11-01", temp = 36.5)))
        val t = PeriodLog.temps(p, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 5))
        assertEquals(listOf(36.4, 36.7), t.map { it.value })
    }

    @Test fun temperatureStepsByFiveHundredths() {
        assertEquals("没量过从 36.5 开始", 36.5, PeriodLog.stepTemp(null, true), 1e-9)
        assertEquals(36.55, PeriodLog.stepTemp(36.5, true), 1e-9); assertEquals(36.45, PeriodLog.stepTemp(36.5, false), 1e-9)
        assertEquals(42.0, PeriodLog.stepTemp(42.0, true), 1e-9); assertEquals(34.0, PeriodLog.stepTemp(34.0, false), 1e-9)
        var t = 36.5; repeat(30) { t = PeriodLog.stepTemp(t, true) }
        assertEquals("加很多次也不出小数尾巴", "38.00℃", PeriodLog.tempText(t))
    }

    @Test fun spellsIncludeTheCurrentOne() {
        val p = PeriodLog.fill(PeriodLog.mark(regular, today), today)                      // 今天是第一天，后面 4 天是补的
        val s = PeriodLog.spells(p.copy(periodDays = p.periodDays), today)
        assertEquals(listOf(28, 28, 10, null), s.map { it.next }); assertEquals("还没到的不算", listOf(5, 5, 5, 1), s.map { it.days })
    }

    // ---------------- 补齐 ----------------

    @Test fun firstDayOffersTheUsualLengthAndCanBeUndone() {
        val d = today.plusDays(18)
        val one = PeriodLog.mark(regular, d)
        assertEquals("先只标一天", regular.periodDays + d.toString(), one.periodDays); assertEquals(4, PeriodLog.missing(one, d).size)
        val p = PeriodLog.fill(one, d)
        assertEquals(5, p.periodDays.size - regular.periodDays.size); assertEquals(4, p.periodAuto.size)
        assertTrue("补过就不再问", PeriodLog.missing(p, d).isEmpty()); assertSame(p, PeriodLog.fill(p, d))
        val u = PeriodLog.undoFill(p)
        assertEquals(one.periodDays, u.periodDays); assertTrue(u.periodAuto.isEmpty())
        assertSame(u, PeriodLog.undoFill(u)); assertSame("标过了不重复", p, PeriodLog.mark(p, d))
        assertEquals("没有记录时按 5 天", 4, PeriodLog.missing(PeriodLog.mark(PrivateState(), today), today).size)
    }

    @Test fun joiningAnExistingPeriodDoesNotOffer() {
        for (d in listOf(ago(5), ago(11))) assertTrue(PeriodLog.missing(PeriodLog.mark(regular, d), d).isEmpty())   // 接在后面、往前补一天
        assertTrue("没标的日子不提", PeriodLog.missing(regular, today).isEmpty())
    }

    @Test fun unmarkingAFilledDayEndsThePeriodThere() {
        val s = today.plusDays(18)
        val p = PeriodLog.unmark(PeriodLog.fill(PeriodLog.mark(regular, s), s), s.plusDays(3))
        assertEquals(3, p.periodDays.size - regular.periodDays.size)
        assertEquals("第一天点错了，补的一起去掉", regular.periodDays, PeriodLog.unmark(PeriodLog.fill(PeriodLog.mark(regular, s), s), s).periodDays)
        assertEquals("自己标的只去掉那一天", regular.periodDays.size - 1, PeriodLog.unmark(regular, ago(9)).periodDays.size)
    }

    // ---------------- 给医生看的记录 ----------------

    private val noted = regular.copy(notes = listOf(
        DayNote(ago(10).toString(), flow = 3, pain = 2, painSet = true, moods = listOf("low"), symptoms = listOf("cramps"), temp = 36.4, memo = "下班后\n很累"),
        DayNote(ago(9).toString()), DayNote(ago(3).toString(), flow = 2, symptoms = listOf("acne")), DayNote(ago(200).toString(), temp = 36.9)))

    @Test fun reportWritesOnlyWhatWasPicked() {
        fun text(k: PeriodReport.Pick, months: Int = 3) = PeriodReport.build(noted, today, months, k).joinToString("\n") { it.text }
        val base = text(PeriodReport.Pick())
        assertTrue(base.contains("腹痛")); assertTrue(base.contains("36.40℃")); assertTrue(base.contains("很多").not())
        assertFalse("心情默认不写", base.contains("低落")); assertFalse("备注默认不写", base.contains("很累"))
        assertFalse("空的那天不列", base.contains(ago(9).toString())); assertFalse("三个月以前的不列", base.contains("36.90"))
        assertFalse("不是经期的日子不写流量", base.lines().first { it.contains(ago(3).toString()) }.contains("流量"))
        val all = text(PeriodReport.Pick(mood = true, memo = true), 12)
        assertTrue(all.contains("低落")); assertTrue(all.contains("很累")); assertTrue(all.contains("36.90"))
        val none = text(PeriodReport.Pick(cycles = false, flow = false, symptoms = false, temp = false))
        assertFalse(none.contains(ago(10).toString()))
    }

    @Test fun reportListsEveryPeriodInRange() {
        val rows = PeriodReport.build(noted, today, 3, PeriodReport.Pick(flow = false, symptoms = false, temp = false)).filter { it.kind == PeriodReport.Kind.ROW }
        assertEquals(3, rows.size); assertTrue(rows[0].text.startsWith(ago(66).toString())); assertTrue(rows[0].text.contains("28"))
    }
}
