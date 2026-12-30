package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.PrivateState
import com.mengding.app.data.Store
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** 每日心情、陪你专注、睡前陪伴的规则 */
class CompanyTest {
    private val d1 = LocalDate.of(2026, 12, 25)

    @Test fun oneMoodADayAndOnlyTodayChanges() {
        var p = Moods.set(PrivateState(), d1.minusDays(1), "sad", "昨天", 1)
        p = Moods.set(p, d1, "happy", "  好  ", 2)
        p = Moods.set(p, d1, "calm", "x".repeat(300), 3)
        assertEquals(listOf("sad", "calm"), p.moods.map { it.mood })
        assertEquals(Moods.MAX, p.moods.last().text.length)
        assertEquals("昨天", Moods.clear(p, d1).moods.single().text)
    }

    @Test fun oldFilesWithoutNewFieldsStillLoad() {
        assertTrue(Store.json.decodeFromString(PrivateState.serializer(), "{}").moods.isEmpty())
        val c = Store.json.decodeFromString(ConfigState.serializer(), "{\"daily\":{\"date\":\"2026-12-24\"}}")
        assertNull(c.focus); assertEquals(0, c.daily.focusDone)
    }

    @Test fun focusPaysOnlyWhenFinishedAndFourTimesADay() {
        val now = Time.now()
        var st = Focus.start(ConfigState(), 25, now)
        assertNull("没到点不结算", Focus.settle(st, now + 24 * 60_000L))
        assertEquals("已经在专注时不能重开", st, Focus.start(st, 45, now))
        assertEquals(0, Focus.cancel(st).economy.points)
        repeat(6) { st = Focus.settle(Focus.start(Focus.cancel(st), 15, now - 15 * 60_000L), now)!!.first }
        assertEquals(20, st.economy.points)
        assertEquals(6, st.daily.focusDone)
        assertNull(st.focus)
        assertNull("不会结算两次", Focus.settle(st, now))
    }

    @Test fun focusLeftSurvivesClockChanges() {
        val f = Focus.start(ConfigState(), 15, 1_000_000L).focus!!
        assertEquals(15 * 60_000L, Focus.left(f, 0L))
        assertEquals(0L, Focus.left(f, Long.MAX_VALUE / 2))
        assertNotNull(f)
    }

    @Test fun breathGoesInHoldOut() {
        assertEquals(12_000, Breath.Step.entries.sumOf { it.ms })
        assertEquals(Breath.Step.IN, Breath.at(0).step); assertEquals(4, Breath.at(0).left)
        assertEquals(Breath.Step.HOLD, Breath.at(4000).step); assertEquals(1f, Breath.at(5000).size, 0f)
        assertEquals(Breath.Step.OUT, Breath.at(6000).step); assertEquals(6, Breath.at(6000).left)
        assertEquals(Breath.at(1234).size, Breath.at(1234 + 12_000L * 50).size, 0f)
        assertTrue(Breath.at(11_990).size < .01f)
    }

    @Test fun everyBedtimeSoundIsThereAndLoopsExactly() {
        val names = mapOf(SootheSound.Kind.RAIN to "sleep_rain", SootheSound.Kind.WAVES to "sleep_sea", SootheSound.Kind.FIRE to "sleep_fire", SootheSound.Kind.WIND to "sleep_wind")
        assertEquals("四个选项各用各的录音", 4, SootheSound.Kind.entries.map { it.res }.toSet().size)
        for (k in SootheSound.Kind.entries) {
            assertEquals("$k", com.mengding.app.R.raw::class.java.getField(names[k]!!).getInt(null), k.res)
            val b = java.io.File("src/main/res/raw/${names[k]}.ogg").readBytes()
            fun find(t: String, back: Boolean = false): Int { val w = t.toByteArray(); val r = 0..b.size - w.size; return (if (back) r.reversed() else r).first { i -> w.indices.all { b[i + it] == w[it] } } }
            fun num(at: Int, n: Int) = (0 until n).fold(0L) { a, i -> a or ((b[at + i].toLong() and 255) shl (8 * i)) }
            val head = find("OpusHead")
            assertEquals("$k 要是立体声", SootheSound.CHANNELS, b[head + 9].toInt())
            val frames = num(find("OggS", back = true) + 6, 8) - num(head + 10, 2)
            assertEquals("$k 一遍的长度要和代码里的一样，不然接头对不上", SootheSound.LOOP.toLong(), frames)
            assertTrue(k.gain > 0f)
        }
        var last = 0f
        for (ms in 0L..60_000L step 1000L) SootheSound.volume(ms).let { assertTrue(it >= last && it <= 1f); last = it }
        assertEquals(0f, SootheSound.volume(0), 0f); assertEquals(1f, SootheSound.volume(600_000), 0f)
        assertTrue(SootheSound.volume(30_000) < SootheSound.volume(50_000))
    }
}
