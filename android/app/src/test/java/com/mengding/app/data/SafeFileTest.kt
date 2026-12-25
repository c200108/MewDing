package com.mengding.app.data

import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.nio.file.Files

/** 数据文件坏了不能丢记录（5.0.1） */
class SafeFileTest {
    private val dir: File = Files.createTempDirectory("md_safe").toFile()
    private val f = SafeFile(dir, "a.json")
    @After fun clean() { dir.deleteRecursively() }

    private fun decode(b: ByteArray): String = String(b).also { require(it.startsWith("ok")) }
    private fun read() = f.read(::decode)
    private fun corrupt(name: String) = File(dir, name).writeText("坏")

    @Test fun firstRunIsFreshNotDamaged() {
        val r = read()
        assertEquals(SafeFile.State.FRESH, r.state); assertNull(r.value)
    }

    @Test fun keepsThePreviousSave() {
        assertTrue(f.write("ok1".toByteArray())); assertTrue(f.write("ok2".toByteArray()))
        assertEquals("ok2", read().value)
        assertEquals("ok1", File(dir, "a.json.bak").readText())
        assertFalse(File(dir, "a.json.tmp").exists())
    }

    @Test fun damagedFileFallsBackAndIsKept() {
        f.write("ok1".toByteArray()); f.write("ok2".toByteArray()); corrupt("a.json")
        val r = read()
        assertEquals(SafeFile.State.RESTORED, r.state); assertEquals("ok1", r.value)
        assertEquals("坏", f.badFiles().single().readText())
        // 再打开一次就是正常状态，再保存也不会把好文件换成坏的
        assertEquals(SafeFile.State.OK, read().state)
        f.write("ok3".toByteArray())
        assertEquals("ok1", File(dir, "a.json.bak").readText())
    }

    @Test fun powerCutBetweenTheTwoMovesStillReads() {
        f.write("ok1".toByteArray()); f.write("ok2".toByteArray())
        File(dir, "a.json").delete()
        assertEquals("ok1", read().value)
    }

    @Test fun bothDamagedAreKeptAndNotOverwritten() {
        f.write("ok1".toByteArray()); f.write("ok2".toByteArray()); corrupt("a.json"); corrupt("a.json.bak")
        assertEquals(SafeFile.State.LOST, read().state)
        f.write("ok新".toByteArray())
        assertEquals(2, f.badFiles().size)
        assertEquals("ok新", read().value)
    }

    @Test fun temporaryReadErrorIsNotDamage() {
        f.write("ok1".toByteArray())
        var n = 0
        val r = f.read { b -> if (++n < 3) error("密钥暂时读不到") else decode(b) }
        assertEquals(SafeFile.State.OK, r.state)
        assertTrue(f.badFiles().isEmpty())
    }

    @Test fun failedSaveKeepsTheOldFile() {
        f.write("ok1".toByteArray())
        File(dir, "a.json.tmp").mkdirs()   // 临时文件写不进去，和存储满了一样
        assertFalse(f.write("ok2".toByteArray()))
        assertEquals("ok1", read().value)
    }

    // ---------- 存储满时没存上的记录 ----------

    /** full = 存不进去；disk = 真正存下的内容；now = 内存里最新的内容 */
    private class Disk {
        var full = false
        val disk = mutableMapOf<String, String>()
        val now = mutableMapOf<String, String>()
        val queue = SaveQueue({ n, b -> if (full) false else { disk[n] = String(b); true } }, { now.getValue(it).toByteArray() })
        fun save(name: String, text: String) { now[name] = text; queue.write(name, text.toByteArray()) }
    }

    @Test fun everyFailedSaveIsRemembered() {
        val d = Disk(); d.save("a", "旧")
        d.full = true
        d.save("a", "新1"); assertTrue(d.queue.failed)
        d.save("a", "新2"); assertTrue("第二次也存不进去，不能当成存上了", d.queue.failed)
        assertFalse(d.queue.retry())
        assertEquals("旧", d.disk["a"])
    }

    @Test fun aLaterSuccessSavesTheOthersToo() {
        val d = Disk(); d.full = true
        d.save("记录", "喝水"); d.save("配置", "萌点")
        d.full = false
        d.save("配置", "萌点2")
        assertFalse("别的文件存上时，之前没存上的一起补存", d.queue.failed)
        assertEquals(mapOf("配置" to "萌点2", "记录" to "喝水"), d.disk.toMap())
    }

    @Test fun retryWritesTheNewestContent() {
        val d = Disk(); d.full = true
        d.save("记录", "1 杯"); d.save("记录", "2 杯")
        d.full = false
        assertTrue(d.queue.retry())
        assertEquals("2 杯", d.disk["记录"])
    }
}
