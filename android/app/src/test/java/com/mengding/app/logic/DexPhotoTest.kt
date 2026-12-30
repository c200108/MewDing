package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** 图鉴和拍照的规则 */
class DexPhotoTest {
    private val day = LocalDate.of(2026, 12, 25)

    @Test fun thirtySixThingsWithIcons() {
        assertEquals(36, Dex.all.map { it.key }.toSet().size)
        Dex.scenes.forEach { s -> assertEquals(12, Dex.all.count { it.scene == s }) }
        Dex.all.forEach { assertTrue(it.key, File("src/main/assets/dex/${it.key}.png").exists()) }
    }

    @Test fun sameDaySameThingsAndNoRepeats() {
        for (s in Dex.scenes) {
            val a = (0 until Dex.SPOTS).map { Dex.hidden(s, it, day).key }
            assertEquals(a, (0 until Dex.SPOTS).map { Dex.hidden(s, it, day).key })
            assertEquals(Dex.SPOTS, a.toSet().size)
        }
        assertNotEquals(Dex.seed("RikaTown", day), Dex.seed("RikaTown", day.plusDays(1)))
        assertNotEquals(Dex.seed("RikaTown", day), Dex.seed("pineforest", day))
    }

    @Test fun everythingShowsUpWithinAYear() {
        val seen = (0L..365L).flatMap { d -> Dex.scenes.flatMap { s -> (0 until Dex.SPOTS).map { Dex.hidden(s, it, day.plusDays(d)).key } } }.toSet()
        assertEquals(36, seen.size)
    }

    @Test fun takeOncePerDayAndPointsAreCapped() {
        var st = ConfigState(); var sum = 0
        for (s in Dex.scenes) for (i in 0 until Dex.SPOTS) { val (n, g) = Dex.take(st, s, i, day)!!; st = n; sum += g.points; assertTrue(g.fresh) }
        assertEquals(Dex.DAILY_POINTS, sum); assertEquals(sum, st.economy.points)
        assertNull(Dex.take(st, "RikaTown", 0, day)); assertNull(Dex.take(st, "PetRoom", 0, day)); assertNull(Dex.take(st, "RikaTown", 9, day))
        assertTrue(Dex.left(st, "RikaTown", day).isEmpty())
        assertEquals(Dex.SPOTS, Dex.left(st, "RikaTown", day.plusDays(1)).size)
        assertEquals(12, st.dex.found.values.sum())
    }

    @Test fun captionCanCarryThePlace() {
        val at = Coord.parse("72,37")
        assertEquals("2026.12.26 · 金沙原 (72, 37)", Photo.caption("2026.12.26 · 金沙原", at))
        assertEquals("2026.12.26 · 金沙原", Photo.caption("2026.12.26 · 金沙原", null))
        assertEquals(Coord(-1, 0), Coord.parse("-1, 0"))
        for (bad in listOf(null, "", "72", "a,b", "1,2,3")) assertNull(Coord.parse(bad))
        assertTrue(!com.mengding.app.data.Settings().photoCoord)
    }

    @Test fun framesNeverCropThePhoto() {
        for (f in Photo.Frame.entries) for ((w, h) in listOf(1080 to 800, 2400 to 1080, 700 to 1500)) {
            val l = Photo.layout(f, w, h)
            assertTrue("$f", l.x > 0 && l.y > 0 && l.x + w < l.w && l.y + h < l.h && l.baseline > l.y + h && l.baseline < l.h)
        }
    }
}
