package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.ui.rateNumber
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

/** 状态条上写的速度，要和补算时真的变化一样 */
class PetRateTest {
    private fun at(h: Int) = LocalDate.of(2026, 12, 26).atTime(h, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
    private fun st(p: Pet, now: Long, out: Boolean = true, doubled: Boolean = false) =
        ConfigState(pets = listOf(p), outingId = if (out) p.id else null, lastSimAt = now, doubleRecoveryUntil = if (doubled) now + 7_200_000L else 0L)

    @Test fun shownRateIsWhatReallyHappens() {
        for (stamina in listOf(85f, 50f, 25f, 12f, 5f)) for (sat in listOf(80f, 15f)) for (sleeping in listOf(false, true))
            for (lulled in listOf(false, true)) for (out in listOf(true, false)) for (hour in listOf(14, 2)) for (dbl in listOf(false, true)) {
                if (sleeping && stamina > 60f) continue
                val now = at(hour)
                val p = Pet("p", "cat", "咪", stamina = stamina, satiety = sat, hydration = 70f, sleeping = sleeping, lulled = lulled)
                val s = st(p, now, out, dbl)
                val r = PetSim.rates(s, p, now)
                val q = PetSim.simulate(s, now + 360_000L).pets.first()   // 6 分钟后
                val why = "体力$stamina 饱食$sat 睡$sleeping 哄$lulled 出门$out $hour 点 双倍$dbl"
                assertEquals(why, r.stamina, (q.stamina - p.stamina) * 10.0, .01)
                assertEquals(why, r.satiety, (q.satiety - p.satiety) * 10.0, .01)
                assertEquals(why, r.hydration, (q.hydration - p.hydration) * 10.0, .01)
            }
    }

    @Test fun stopsAtTheEnds() {
        val now = at(14)
        val empty = Pet("p", "cat", "咪", stamina = 50f, satiety = 0f, hydration = 0f)
        PetSim.rates(st(empty, now), empty, now).let { assertEquals(0.0, it.satiety, 0.0); assertEquals(0.0, it.hydration, 0.0); assertEquals(-8.0, it.stamina, 0.0) }
        val full = Pet("p", "cat", "咪", stamina = 100f)
        assertEquals(0.0, PetSim.rates(st(full, now, out = false), full, now).stamina, 0.0)
    }

    @Test fun numberText() {
        assertEquals("−6", rateNumber(-6.0)); assertEquals("+12", rateNumber(12.0)); assertEquals("−4.2", rateNumber(-4.2)); assertEquals("−2.1", rateNumber(-2.1))
        assertNull(rateNumber(0.0)); assertNull(rateNumber(.02))
    }
}
