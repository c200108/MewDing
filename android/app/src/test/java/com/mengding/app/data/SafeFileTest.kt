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

    // ---------- 后台保存 ----------

    /** jobs = 交给后台、还没跑的活；手动跑，方便看先后 */
    private class Later {
        val d = Disk(); val jobs = ArrayDeque<Runnable>(); val results = mutableListOf<Boolean>(); var encoded = 0
        val queue = SaveQueue({ n, b -> if (d.full) false else { d.disk[n] = String(b); true } }, { encoded++; d.now.getValue(it).toByteArray() })
        val saver = BackgroundSaver(queue, { jobs += it }) { results += it }
        fun set(name: String, text: String) { d.now[name] = text; saver.mark(name) }
        fun runAll() { while (jobs.isNotEmpty()) jobs.removeFirst().run() }
    }

    @Test fun manyChangesAreSavedOnce() {
        val l = Later(); repeat(20) { l.set("记录", "$it 杯") }
        assertTrue("还没轮到后台，不能卡在这里写盘", l.d.disk.isEmpty())
        l.runAll()
        assertEquals("19 杯", l.d.disk["记录"]); assertEquals(1, l.encoded)
    }

    @Test fun flushSavesWhatIsWaiting() {
        val l = Later(); l.set("记录", "喝水"); l.set("配置", "萌点")
        l.saver.flush()
        assertEquals(mapOf("记录" to "喝水", "配置" to "萌点"), l.d.disk.toMap())
        l.runAll(); assertEquals("后面轮到时没有要存的，不重复写", 2, l.encoded)
    }

    @Test fun nextSaveAlsoBringsBackWhatFailed() {
        val l = Later(); l.d.full = true; l.set("记录", "喝水"); l.runAll()
        l.d.full = false; l.set("配置", "萌点"); l.runAll()
        assertEquals(mapOf("记录" to "喝水", "配置" to "萌点"), l.d.disk.toMap()); assertFalse(l.results.last())
    }

    @Test fun backgroundFailureIsReportedAndRetried() {
        val l = Later(); l.d.full = true; l.set("记录", "喝水"); l.runAll()
        assertEquals(listOf(true), l.results)
        l.d.full = false; assertTrue(l.saver.retry()); assertEquals("喝水", l.d.disk["记录"]); assertFalse(l.results.last())
    }

    @Test fun nothingIsWrittenAfterErase() {
        val l = Later(); l.set("记录", "喝水"); l.saver.clear(); l.runAll()
        assertTrue(l.d.disk.isEmpty())
    }

    @Test fun brokenEncodeCountsAsNotSaved() {
        var ok = false; val disk = mutableMapOf<String, String>()
        val q = SaveQueue({ n, b -> disk[n] = String(b); true }, { if (ok) "好".toByteArray() else error("密钥暂时读不到") })
        q.save("a"); assertTrue(q.failed); assertFalse(q.retry())
        ok = true; assertTrue(q.retry()); assertEquals("好", disk["a"])
    }

    @Test fun realThreadsKeepTheLastValue() {
        val disk = java.util.concurrent.ConcurrentHashMap<String, String>(); val now = java.util.concurrent.atomic.AtomicInteger()
        val pool = java.util.concurrent.Executors.newSingleThreadExecutor()
        val s = BackgroundSaver(SaveQueue({ n, b -> Thread.sleep(1); disk[n] = String(b); true }, { "${now.get()}".toByteArray() }), pool) {}
        repeat(500) { now.incrementAndGet(); s.mark("a"); if (it % 97 == 0) s.flush() }
        s.flush(); assertEquals("500", disk["a"])
        pool.shutdown(); assertTrue(pool.awaitTermination(5, java.util.concurrent.TimeUnit.SECONDS)); assertEquals("500", disk["a"])
    }
}
