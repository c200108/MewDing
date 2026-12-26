package com.mengding.app.notify

import com.mengding.app.logic.Catalog
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File

/** 提醒渠道的声音按名字找：名字对应的文件都在，代码里也不再用会变的资源编号 */
class ReminderSoundTest {
    @Test fun everySoundFileExists() {
        val raw = File("src/main/res/raw").list()!!.map { it.substringBefore('.') }.toSet()
        assertTrue("ding" in raw && "note_ring" in raw)
        Catalog.all.forEach { assertTrue(it.key, "cry_${it.key}" in raw) }
        assertEquals("android.resource://p/raw/ding", Notifier.soundUri("p", "ding"))
    }

    @Test fun noNumericIds() {
        val s = File("src/main/java/com/mengding/app/notify/Notifier.kt").readText()
        assertTrue(Regex("""setSound\(Uri\.parse\((?!soundUri)""").find(s) == null)
        assertTrue("R.raw." !in s.lines().filterNot { it.trim().startsWith("*") }.joinToString("\n"))
    }
}
