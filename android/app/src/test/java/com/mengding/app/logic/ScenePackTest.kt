package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Store
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.io.File
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.file.Files
import java.security.MessageDigest
import java.util.zip.ZipEntry
import java.util.zip.ZipOutputStream

/** 立体场景资源包：下载（续传、换线路、404）、导入、核对、解开、清理。下载走本机起的测试服务 */
class ScenePackTest {
    private lateinit var root: File
    private lateinit var server: ServerSocket
    private val hits = mutableListOf<String>()
    private val zip = zipOf("a.bytes" to 300_000, "tex.bytes" to 200_000)
    private val sha = MessageDigest.getInstance("SHA-256").digest(zip).joinToString("") { "%02x".format(it) }
    private var free = Long.MAX_VALUE / 2

    private fun zipOf(vararg f: Pair<String, Int>) = ByteArrayOutputStream().also { o -> ZipOutputStream(o).use { z -> f.forEach { (n, s) -> z.putNextEntry(ZipEntry(n)); z.write(kotlin.random.Random(s).nextBytes(s)); z.closeEntry() } } }.toByteArray()
    private fun files(data: ByteArray = zip, hash: String = sha, count: Int = 2) = PackFiles(root, data.size.toLong(), hash, count, "test.zip") { free }
    private fun url(p: String) = "http://127.0.0.1:${server.localPort}/$p"

    @Before fun up() {
        root = Files.createTempDirectory("pack").toFile()
        server = ServerSocket(0, 50, InetAddress.getByName("127.0.0.1"))
        kotlin.concurrent.thread(isDaemon = true) { while (!server.isClosed) runCatching { server.accept().use(::answer) } }
    }
    private fun answer(c: java.net.Socket) {
        val lines = c.getInputStream().bufferedReader().let { r -> generateSequence { r.readLine()?.takeIf { it.isNotEmpty() } }.toList() }
        val p = lines[0].split(' ')[1].drop(1); val r = lines.firstOrNull { it.startsWith("Range:") }?.substringAfter(": ")
        synchronized(hits) { hits += p + (r?.let { " $it" } ?: "") }
        val from = r?.removePrefix("bytes=")?.removeSuffix("-")?.toInt() ?: 0
        val o = c.getOutputStream()
        fun send(code: Int, body: ByteArray, at: Int = 0, n: Int = body.size - at) { o.write("HTTP/1.1 $code X\r\nContent-Length: ${body.size - at}\r\nConnection: close\r\n\r\n".toByteArray()); o.write(body, at, n); o.flush() }
        val part = if (from > 0) 206 else 200
        when (p) {
            "ok" -> send(part, zip, from)
            "norange" -> send(200, zip)
            "cut" -> send(part, zip, from, 200_000)
            "page" -> send(200, "<html>busy</html>".toByteArray())
            "fake" -> send(200, ByteArray(zip.size))
            "busy" -> send(503, ByteArray(0))
            else -> send(404, ByteArray(0))
        }
    }
    @After fun down() { server.close(); root.deleteRecursively() }

    private fun why(f: () -> Unit): ScenePack.Why? { try { f() } catch (e: PackError) { return e.why }; fail("应该报错"); return null }

    @Test fun 下载核对装好() {
        val f = files(); val seen = mutableListOf<Float>()
        f.download(listOf(url("ok")), { false }) { p, m -> assertFalse(m); seen += p }
        assertEquals(1f, seen.last()); f.install(f.part)
        assertTrue(f.installed); assertFalse(f.part.exists())
        assertEquals(setOf("a.bytes", "tex.bytes", "ok"), f.home.list()!!.toSet()); assertEquals(300_000L, File(f.home, "a.bytes").length())
    }
    @Test fun 断了换线路接着下() {
        val f = files(); var mirror = false
        f.download(listOf(url("cut"), url("ok")), { false }) { _, m -> mirror = m }
        assertTrue(mirror); assertTrue(hits.toString(), hits.last().startsWith("ok bytes=")); f.install(f.part); assertTrue(f.installed)
    }
    @Test fun 对方不支持续传就从头下() {
        val f = files(); root.mkdirs(); f.part.writeBytes(zip.copyOf(1000))
        f.download(listOf(url("norange")), { false }) { _, _ -> }; f.install(f.part); assertTrue(f.installed)
    }
    @Test fun 没公开时不去试镜像() {
        assertEquals(ScenePack.Why.NOT_PUBLISHED, why { files().download(listOf(url("none"), url("ok")), { false }) { _, _ -> } })
        assertEquals(listOf("none"), hits)
    }
    @Test fun 报错网页和繁忙都换下一条() {
        val f = files(); f.download(listOf(url("page"), url("busy"), url("ok")), { false }) { _, _ -> }; assertEquals(3, hits.size); assertEquals(zip.size.toLong(), f.part.length())
    }
    @Test fun 都连不上留着半截() {
        val f = files(); assertEquals(ScenePack.Why.NET, why { f.download(listOf(url("cut"), url("busy")), { false }) { _, _ -> } }); assertTrue(f.partial > 0.2f)
    }
    @Test fun 内容不对不装() {
        val f = files(); f.download(listOf(url("fake")), { false }) { _, _ -> }
        assertEquals(ScenePack.Why.DAMAGED, why { f.install(f.part) }); assertFalse(f.installed); assertFalse(f.part.exists())
    }
    @Test fun 停下来留着进度() {
        val f = files(); var stop = false
        f.download(listOf(url("ok"), url("ok")), { stop }) { _, _ -> stop = true }
        assertEquals(1, hits.size); assertTrue(f.part.length() in 1 until zip.size.toLong())
    }
    @Test fun 空间不够先说() {
        free = 1_000_000
        assertEquals(ScenePack.Why.SPACE, why { files().download(listOf(url("ok")), { false }) { _, _ -> } }); assertTrue(hits.isEmpty())
        assertEquals(ScenePack.Why.SPACE, why { files().receive { zip.inputStream() } })
    }
    @Test fun 从手机里选() {
        val f = files(); f.install(f.receive { zip.inputStream() }); assertTrue(f.installed)
        assertEquals(listOf(f.home.name), root.list()!!.toList())
    }
    @Test fun 选错文件() {
        val f = files()
        for (bad in listOf(ByteArray(10), ByteArray(zip.size), ByteArray(zip.size + 1))) assertEquals(ScenePack.Why.WRONG_FILE, why { f.receive { bad.inputStream() } })
        assertEquals(ScenePack.Why.WRONG_FILE, why { f.receive { throw java.io.FileNotFoundException() } })
        assertTrue(root.list().orEmpty().isEmpty())
    }
    @Test fun 包里混进别的路径不解() {
        val z = zipOf("../x.bytes" to 10); val h = MessageDigest.getInstance("SHA-256").digest(z).joinToString("") { "%02x".format(it) }
        val f = files(z, h, 1); root.mkdirs(); f.part.writeBytes(z)
        try { f.install(f.part); fail() } catch (_: java.io.IOException) {}
        assertFalse(f.installed); assertFalse(File(root.parentFile, "x.bytes").exists())
    }
    @Test fun 中途被杀后清理() {
        val f = files(); root.mkdirs(); f.part.writeBytes(ByteArray(5)); File(root, "unpack.tmp").mkdirs(); File(root, "import.part").writeText("x"); File(root, "oldversion").mkdirs(); f.home.mkdirs()
        File(root, "download.part").writeBytes(ByteArray(7)); assertTrue("上一版的半份不算进度", f.part.length() == 5L)
        f.tidy(); assertEquals(listOf(f.part.name), root.list()!!.toList())     // 没写完标记的场景目录也不算数
        f.part.writeBytes(zip); f.install(f.part); f.part.writeText("x"); f.tidy(); assertEquals(listOf(f.home.name), root.list()!!.toList())
    }
    @Test fun 新装默认像素场景_老存档没有这个字段当作打开() {
        assertFalse(Store.fresh().settings.home3d)
        val old = Store.json.decodeFromString(ConfigState.serializer(), "{\"settings\":{\"waterOn\":true}}")
        assertTrue(old.settings.home3d); assertEquals(0, old.settings.sceneAsked)
    }
    @Test fun 每一版只问一次() {
        assertTrue(ScenePack.shouldAsk(home3d = true, ready = false, asked = 0))
        assertFalse(ScenePack.shouldAsk(true, true, 0)); assertFalse(ScenePack.shouldAsk(false, false, 0)); assertFalse(ScenePack.shouldAsk(true, false, ScenePackInfo.VERSION))
    }
    // ---------- 测试包自带的资源包 ----------

    private val newZip = zipOf("a.bytes" to 310_000, "tex.bytes" to 200_000)
    private fun newer() = files(newZip, MessageDigest.getInstance("SHA-256").digest(newZip).joinToString("") { "%02x".format(it) })
    private fun oldInstalled() = files().also { f -> f.installFrom { zip.inputStream() }; assertTrue(f.installed) }

    @Test fun 带了用带的校验值_没带用公开的() {
        val own = PackSpec("MewDing-scene3d-2.zip", 5, "abc", 35)
        assertEquals(own, PackSpec.pick(own)); assertEquals(PackSpec.PUBLIC, PackSpec.pick(PackSpec("", 0, "", 0)))
        assertEquals(ScenePackInfo.SHA256, PackSpec.PUBLIC.sha); assertEquals(ScenePackInfo.SIZE, PackSpec.PUBLIC.size)
    }
    @Test fun 只给用着立体场景又没装好的自动装() {
        assertTrue(ScenePack.autoInstall(bundled = true, installed = false, home3d = true, supported = true))
        assertFalse(ScenePack.autoInstall(false, false, true, true)); assertFalse(ScenePack.autoInstall(true, true, true, true))
        assertFalse(ScenePack.autoInstall(true, false, false, true)); assertFalse(ScenePack.autoInstall(true, false, true, false))
    }
    @Test fun 旧的换成新的_装好才清掉旧的() {
        val old = oldInstalled(); val new = newer()
        new.tidy(keepOld = true); assertTrue(old.installed)
        new.installFrom { assertTrue(old.installed); newZip.inputStream() }; assertTrue(new.installed); assertTrue(old.installed)
        new.tidy(); assertFalse(old.installed); assertEquals(listOf(new.home.name), root.list()!!.toList())
    }
    @Test fun 换回正式包_清掉带的那份再走下载() {
        val new = newer().also { it.installFrom { newZip.inputStream() } }; val public = files()
        public.tidy(); assertFalse(new.installed); assertFalse(public.installed); assertTrue(root.list()!!.isEmpty())
        public.download(listOf(url("ok")), { false }) { _, _ -> }; public.install(public.part); assertTrue(public.installed)
    }
    /** 装新的出错以后：新的不算装好，旧的还在，不留半截文件；重启清理也不动旧的 */
    private fun keepsOld(why: ScenePack.Why, f: PackFiles, old: PackFiles, open: () -> java.io.InputStream) {
        assertEquals(why, (ScenePack.outcome({ false }) { f.installFrom(open) } as ScenePack.State.Failed).why)
        assertFalse(f.installed); assertTrue(old.installed); assertEquals(listOf(old.home.name), root.list()!!.toList())
        f.tidy(keepOld = true); assertTrue(old.installed)
    }
    @Test fun 带的包内容不对_旧的还在() = keepsOld(ScenePack.Why.DAMAGED, newer(), oldInstalled()) { ByteArray(newZip.size).inputStream() }
    @Test fun 空间不够_旧的还在() { val old = oldInstalled(); free = 1_000_000; keepsOld(ScenePack.Why.SPACE, newer(), old) { newZip.inputStream() } }
    @Test fun 抄到一半断了_旧的还在() = keepsOld(ScenePack.Why.SAVE, newer(), oldInstalled()) {
        object : java.io.FilterInputStream(newZip.inputStream()) {
            var n = 0
            override fun read(b: ByteArray, off: Int, len: Int): Int { if (n++ > 1) throw java.io.IOException("断了"); return super.read(b, off, minOf(len, 1000)) }
        }
    }
    @Test fun 解到一半出错_旧的还在() {
        // 校验值对、但里面少一个文件：解完才发现数目不对
        val sha = MessageDigest.getInstance("SHA-256").digest(newZip).joinToString("") { "%02x".format(it) }
        keepsOld(ScenePack.Why.SAVE, files(newZip, sha, 3), oldInstalled()) { newZip.inputStream() }
    }
    @Test fun 装失败了再试能装上() {
        val old = oldInstalled(); val new = newer(); keepsOld(ScenePack.Why.DAMAGED, new, old) { ByteArray(3).inputStream() }
        new.installFrom { newZip.inputStream() }; new.tidy(); assertTrue(new.installed); assertFalse(old.installed)
    }

    @Test fun 出错变成提示_不往外抛() {
        val f = files()
        assertEquals(ScenePack.Why.NOT_PUBLISHED, (ScenePack.outcome({ false }) { f.download(listOf(url("none")), { false }) { _, _ -> } } as ScenePack.State.Failed).why)
        assertEquals(ScenePack.Why.SAVE, (ScenePack.outcome({ false }) { throw java.io.IOException("disk") } as ScenePack.State.Failed).why)
        assertEquals(ScenePack.State.None, ScenePack.outcome({ true }) { throw java.io.IOException("stop") }); assertEquals(null, ScenePack.outcome({ false }) {})
    }
}
