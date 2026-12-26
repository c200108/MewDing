package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Profile
import com.mengding.app.data.SleepLog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** 节日和健康数据的规则 */
class FestiveHealthTest {
    private val st = ConfigState(profile = Profile(birthday = "2000-02-29"))
    private fun day(s: String) = Festive.of(st, LocalDate.parse(s))?.key

    @Test fun knowsTheDays() {
        assertEquals("spring", day("2027-02-05")); assertEquals("spring", day("2027-02-06")); assertEquals("spring", day("2027-02-11"))
        assertEquals("lantern", day("2027-02-20")); assertEquals("dragonboat", day("2027-06-09")); assertEquals("midautumn", day("2027-09-15"))
        assertEquals("national", day("2027-10-07")); assertNull(day("2027-10-08"))
        assertEquals("christmas", day("2026-12-25")); assertEquals("newyear", day("2027-01-01")); assertNull(day("2027-03-10"))
    }

    /** 十个日子：每个日子都要指到对的那套图，四种风格各四件，一张都不能少 */
    @Test fun everyFestivalHasItsFrame() {
        fun art(s: String) = Festive.of(st, LocalDate.parse(s))?.art
        assertEquals(listOf("newyear", "spring", "lantern", "dragon", "midautumn", "solstice", "xmas", "birthday"),
            listOf("2027-01-01", "2027-02-06", "2027-02-20", "2027-06-09", "2027-09-15", "2027-12-22", "2026-12-25", "2027-02-28").map(::art))
        assertEquals("national", art("2027-10-01"))
        assertEquals("撞上生日先过生日", "birthday", Festive.of(st.copy(profile = Profile(birthday = "2001-12-25")), LocalDate.parse("2026-12-25"))?.art)
        val dir = java.io.File("src/main/assets/fest"); val list = java.io.File(dir, "parts.json").readText()
        for (s in listOf("pixel", "cream", "comic", "line")) for (d in listOf("newyear", "spring", "lantern", "dragon", "midautumn", "solstice", "xmas", "birthday", "national", "adoption"))
            for (n in listOf("garland", "corner", "center", "prop")) { val k = "${s}_${d}_$n"; assertTrue(k, java.io.File(dir, "$k.webp").length() > 0 && "\"$k\"" in list) }
    }

    @Test fun birthdayWorksInCommonYears() {
        assertEquals("birthday", day("2027-02-28")); assertEquals("birthday", day("2028-02-29")); assertNull(day("2028-02-28"))
        assertFalse(Festive.birthday(null, LocalDate.parse("2027-02-28"))); assertFalse(Festive.birthday("坏的", LocalDate.parse("2027-02-28")))
    }

    @Test fun adoptionDay() {
        val at = LocalDateTime.of(2026, 3, 9, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val s = ConfigState(pets = listOf(Pet("a", "cat", "团子", adoptedAt = at)))
        assertEquals("adopt", Festive.of(s, LocalDate.parse("2027-03-09"))?.key); assertEquals("adoption", Festive.of(s, LocalDate.parse("2027-03-09"))?.art)
        // 撞上节日先过领养纪念日，撞上生日先过生日
        val x = LocalDateTime.of(2025, 12, 25, 12, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(); val both = s.copy(pets = listOf(Pet("a", "cat", "团子", adoptedAt = x)))
        assertEquals("adopt", Festive.of(both, LocalDate.parse("2026-12-25"))?.key)
        assertEquals("birthday", Festive.of(both.copy(profile = Profile(birthday = "2000-12-25")), LocalDate.parse("2026-12-25"))?.key)
    }

    @Test fun giftOnlyOnTheDayAndOnlyOnce() {
        val xmas = LocalDate.parse("2026-12-25")
        val got = Festive.claim(st, "hat", "christmas", xmas)
        assertEquals(listOf("hat"), got.economy.ownedOutfits)
        assertEquals(got, Festive.claim(got, "hat", "christmas", xmas))
        assertEquals(st, Festive.claim(st, "hat", "christmas", xmas.plusDays(1)))
        assertEquals(st, Festive.claim(st, "hat", null, xmas))
    }

    private fun ms(s: String) = LocalDateTime.parse(s).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun span(a: String, b: String) = HealthData.Span(ms(a), ms(b))

    @Test fun picksTheMainSleepOfEachNight() {
        val n = HealthData.nights(listOf(
            span("2026-12-24T23:30:00", "2026-12-25T07:00:00"), span("2026-12-25T07:20:00", "2026-12-25T10:30:00"),
            span("2026-12-25T13:00:00", "2026-12-25T16:30:00"), span("2026-12-26T01:10:00", "2026-12-26T08:00:00"), span("2026-12-26T21:00:00", "2026-12-26T22:00:00")))
        assertEquals(setOf(LocalDate.parse("2026-12-24"), LocalDate.parse("2026-12-25")), n.keys)
        assertEquals(ms("2026-12-24T23:30:00"), n[LocalDate.parse("2026-12-24")]!!.from)
        assertEquals(ms("2026-12-26T01:10:00"), n[LocalDate.parse("2026-12-25")]!!.from)
    }

    @Test fun neverTouchesWhatTheUserWrote() {
        val d = LocalDate.parse("2026-12-24"); val s = span("2026-12-24T23:30:00", "2026-12-25T07:00:00")
        val mine = PrivateState(sleeps = listOf(SleepLog("2026-12-24", bedAt = 5L)))
        assertTrue(HealthData.fillable(mine, mapOf(d to s)).isEmpty())
        assertEquals(mine, HealthData.accept(mine, d, s))
        assertEquals(s.from, HealthData.accept(PrivateState(), d, s).sleeps.single().bedAt)
    }
}
