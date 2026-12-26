package com.mengding.app.data

import java.io.File
import java.io.FileOutputStream
import java.nio.file.Files
import java.nio.file.StandardCopyOption

/**
 * 记着哪些文件还没存进去（多半是手机存储满了）：下一次有文件存成功，或者调 [retry] 时，用最新内容补存。
 * put 写文件，成功返回 true；encode 给出某个文件现在该存的内容。
 */
class SaveQueue(private val put: (String, ByteArray) -> Boolean, private val encode: (String) -> ByteArray) {
    private val waiting = linkedSetOf<String>()
    val failed: Boolean get() = waiting.isNotEmpty()

    fun write(name: String, bytes: ByteArray) {
        if (!put(name, bytes)) { waiting += name; return }
        waiting -= name
        if (failed) retry()
    }

    /** 存这个文件最新的内容。内容排不出来（比如系统密钥库一时读不到）也算没存上，留着下次再试 */
    fun save(name: String) {
        val bytes = runCatching { encode(name) }.getOrNull()
        if (bytes == null) waiting += name else write(name, bytes)
    }

    /** 补存；返回是不是全都存上了 */
    fun retry(): Boolean {
        waiting.toList().forEach { n -> if (runCatching { put(n, encode(n)) }.getOrDefault(false)) waiting -= n }
        return !failed
    }

    fun clear() = waiting.clear()
}

/**
 * 后台保存：[mark] 只记下「这个文件要存」就返回，排成文字、加密、写盘都在 [run] 的线程里做。
 * 连着改好几次时，只存最后的样子。内存里的数据都是不可变的，后台排文字时界面再改也不会混在一起。
 * [flush] 等手上的存完、再把剩下的当场存掉：退到后台、通知和小组件打卡、闪退时用。
 */
class BackgroundSaver(private val queue: SaveQueue, private val run: java.util.concurrent.Executor, private val done: (failed: Boolean) -> Unit) {
    private val dirty = linkedSetOf<String>()
    private val disk = Any()

    fun mark(name: String) {
        // 已经排着队的不用再叫一次：轮到它时存的就是最新的
        if (synchronized(dirty) { dirty.add(name) }) run.execute(::flush)
    }

    fun flush() = synchronized(disk) {
        while (true) {
            val name = synchronized(dirty) { dirty.firstOrNull()?.also { dirty -= it } } ?: break
            queue.save(name)
            done(queue.failed)
        }
    }

    /** 先存完，再把以前没存上的补一次；返回是不是都存上了 */
    fun retry(): Boolean = synchronized(disk) {
        flush()
        if (queue.failed) queue.retry()
        done(queue.failed)
        !queue.failed
    }

    /** 注销：不存了，排着队的也扔掉。返回时保证没有正在写的 */
    fun clear() = synchronized(disk) {
        synchronized(dirty) { dirty.clear() }
        queue.clear()
        done(false)
    }
}

/**
 * 一个数据文件的安全读写：name 是正在用的，name.bak 是上一次保存的好文件。
 * 保存：先写 name.tmp 并落盘，再把 name 挪成 name.bak，最后把 tmp 换上来；任何一步断电，至少剩一份完整的。
 * 读取：name 读不出来就把它改名成 name.bad-时间（留着，不覆盖），改用 name.bak。
 */
class SafeFile(private val dir: File, private val name: String) {
    enum class State {
        /** 没有文件：第一次使用 */
        FRESH,
        OK,
        /** 正在用的那份坏了，已经用上一份恢复 */
        RESTORED,
        /** 两份都读不出来；坏文件都留着 */
        LOST,
    }

    class Loaded<T>(val value: T?, val state: State)

    private val main = File(dir, name)
    private val bak = File(dir, "$name.bak")
    private val tmp = File(dir, "$name.tmp")

    /** 存不进去（比如手机存储满了）返回 false，原来的文件不动 */
    fun write(bytes: ByteArray): Boolean = runCatching {
        FileOutputStream(tmp).use { it.write(bytes); it.flush(); it.fd.sync() }
        if (main.exists()) move(main, bak)
        move(tmp, main)
    }.onFailure {
        tmp.delete()
        if (!main.exists() && bak.exists()) runCatching { bak.copyTo(main) }
    }.isSuccess

    fun <T : Any> read(decode: (ByteArray) -> T): Loaded<T> {
        if (!main.exists() && !bak.exists()) return Loaded(null, State.FRESH)
        attempt(main, decode)?.let { return Loaded(it, State.OK) }
        val old = attempt(bak, decode)
        quarantine(main)
        if (old == null) { quarantine(bak); return Loaded(null, State.LOST) }
        runCatching { bak.copyTo(main, overwrite = true) }
        return Loaded(old, State.RESTORED)
    }

    /** 系统密钥库刚开机时偶尔会临时读不到密钥，隔一会儿再试，别急着当成文件坏了 */
    private fun <T : Any> attempt(f: File, decode: (ByteArray) -> T): T? {
        if (!f.exists()) return null
        repeat(TRIES) { i ->
            runCatching { decode(f.readBytes()) }.getOrNull()?.let { return it }
            if (i < TRIES - 1) Thread.sleep(RETRY_MS)
        }
        return null
    }

    private fun quarantine(f: File) {
        if (!f.exists()) return
        var n = System.currentTimeMillis()
        while (File(dir, "$name.bad-$n").exists()) n++
        runCatching { move(f, File(dir, "$name.bad-$n")) }
        badFiles().dropLast(KEEP_BAD).forEach { it.delete() }
    }

    /** 留下的坏文件，从旧到新 */
    fun badFiles(): List<File> =
        dir.listFiles { f -> f.name.startsWith("$name.bad-") }.orEmpty().sortedBy { it.name }

    private fun move(from: File, to: File) {
        Files.move(from.toPath(), to.toPath(), StandardCopyOption.REPLACE_EXISTING)
    }

    private companion object {
        const val TRIES = 3
        const val RETRY_MS = 120L
        const val KEEP_BAD = 4
    }
}
