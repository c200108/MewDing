package com.mengding.app.logic

import android.content.Context
import android.net.ConnectivityManager
import android.net.Uri
import com.mengding.app.BuildConfig
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Store
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
import java.io.File
import java.io.IOException
import java.io.InputStream
import java.io.RandomAccessFile
import java.security.MessageDigest
import java.util.zip.ZipInputStream

/**
 * 立体场景资源包：1.2.0 起不打进安装包，用户要用立体场景时才下载，或者从手机里选一个下好的。
 * 装在 files/scene3d/<sha256 前 12 位>/，Unity 直接读里面的 .bytes（UnityBridge.scenePackDir）。
 * 不管从哪来，大小和 sha256 都要和 [ScenePackInfo] 一致；先解到临时目录，全部写完再改名，中途断掉不会留下半个场景。
 * 没装好之前首页用像素场景，也不启动 Unity。
 */
object ScenePack {
    enum class Why { NOT_PUBLISHED, NET, SPACE, DAMAGED, WRONG_FILE, SAVE }
    sealed class State {
        object None : State()
        data class Downloading(val progress: Float, val mirror: Boolean) : State()
        /** 正在核对、解开（下载完，或从手机里选了文件） */
        object Installing : State()
        object Ready : State()
        data class Failed(val why: Why, val msg: String) : State()
    }

    private val _state = MutableStateFlow<State>(State.None)
    val state: StateFlow<State> = _state
    val ready get() = _state.value == State.Ready
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    @Volatile private var cancel = false
    private lateinit var root: File

    private val files by lazy { PackFiles(root, ScenePackInfo.SIZE, ScenePackInfo.SHA256, ScenePackInfo.FILES) }
    /** Unity 从这里读场景；没装是空的 */
    val dir: String? get() = if (ready) files.home.path else null
    val sizeMb = Math.round(ScenePackInfo.SIZE / 1e6).toInt()

    /** 首页要不要用立体场景：选了它，资源包也装好了 */
    fun on(c: ConfigState) = c.settings.home3d && ready
    /** 选了立体场景但资源包还没有，而且还没问过：更新上来的老用户首页弹一次 */
    fun shouldAsk(home3d: Boolean, ready: Boolean, asked: Int) = home3d && !ready && asked < ScenePackInfo.VERSION

    fun init(ctx: Context) {
        root = File(ctx.filesDir, "scene3d")
        if (files.installed) _state.value = State.Ready
        scope.launch { runCatching { files.tidy() } }
    }

    /** 现在用的是不是按流量算的网络（不是 Wi-Fi） */
    fun metered(ctx: Context) = runCatching { (ctx.getSystemService(Context.CONNECTIVITY_SERVICE) as ConnectivityManager).isActiveNetworkMetered }.getOrDefault(true)

    private fun sources(): List<String> {
        // 开发版可以把下载地址换成电脑上的测试服务（files/scene3d_url.txt，一行一个）；用户包里没有这段
        if (BuildConfig.DEV_TOOLS) File(root.parentFile, "scene3d_url.txt").takeIf { it.exists() }?.readLines()?.map { it.trim() }?.filter { it.isNotEmpty() }?.let { if (it.isNotEmpty()) return it }
        val url = "https://github.com/${UpdateCheck.REPO}/releases/download/${ScenePackInfo.RELEASE}/${ScenePackInfo.NAME}"
        return listOf(url) + Updater.mirrorPrefixes.map { it + url }
    }

    private val busy get() = _state.value.let { it is State.Downloading || it == State.Installing }

    @Synchronized
    fun download() {
        if (busy || ready) return
        cancel = false
        _state.value = State.Downloading(files.partial, false)
        scope.launch {
            guarded {
                files.download(sources(), { cancel }) { p, mirror -> _state.value = State.Downloading(p, mirror) }
                if (!cancel) install(files.part)
            }
        }
    }

    /** 停下来；已经下了的留着，下次接着下 */
    fun cancelDownload() { cancel = true }

    /** 从手机里选的资源包 */
    @Synchronized
    fun import(ctx: Context, uri: Uri) {
        if (busy || ready) return
        cancel = false
        _state.value = State.Installing
        val app = ctx.applicationContext
        scope.launch {
            guarded {
                val got = files.receive { app.contentResolver.openInputStream(uri) ?: throw IOException("null") }
                install(got)
            }
        }
    }

    private fun install(f: File) {
        _state.value = State.Installing
        files.install(f)
        // 是用户自己点了下载或导入：装好直接换成立体场景
        Store.update { it.copy(settings = it.settings.copy(home3d = true)) }
        _state.value = State.Ready
    }

    // 别叫 run：协程里会调到 Kotlin 自带的 run，出错就没人接、直接闪退
    private fun guarded(f: () -> Unit) { outcome({ cancel && !ready }, f)?.let { _state.value = it } }

    /** 跑一段下载 / 导入，出错或中途停下时该换成什么状态；null = 正常做完，状态已经由它自己换好 */
    internal fun outcome(stopped: () -> Boolean, f: () -> Unit): State? = try {
        f(); if (stopped()) State.None else null
    } catch (e: PackError) { State.Failed(e.why, e.message ?: "") }
    catch (e: Throwable) { if (stopped()) State.None else State.Failed(Why.SAVE, tr("保存场景资源时出错了，请再试一次")) }

    /** 删掉资源包腾地方，首页换回像素场景；以后还能再下 */
    fun delete() {
        if (busy) return
        Store.update { it.copy(settings = it.settings.copy(home3d = false)) }
        scope.launch { runCatching { root.deleteRecursively() }; _state.value = State.None }      // 删完才能再点下载，免得把刚开始下的一起删了
    }

    fun dismissError() { if (_state.value is State.Failed) _state.value = State.None }
}

class PackError(val why: ScenePack.Why, msg: String) : IOException(msg)

/** 资源包在手机里的文件：下载、核对、解开、清理。不碰安卓接口，单测直接跑 */
class PackFiles(private val root: File, private val size: Long, private val sha: String, private val count: Int, private val space: (File) -> Long = { it.usableSpace }) {
    val home = File(root, sha.take(12))
    val part = File(root, "download.part")
    private val picked = File(root, "import.part")
    private val tmp = File(root, "unpack.tmp")
    private val name = Regex("[A-Za-z0-9_]+\\.bytes")

    val installed get() = File(home, OK).exists()
    val partial get() = (part.length().toFloat() / size).coerceIn(0f, 1f)

    /** 启动时：半截的解包、选到一半的文件、旧版本的资源包都删掉；没下完的留着续传 */
    fun tidy() {
        root.listFiles()?.forEach { f ->
            if (f == home && installed) return@forEach
            if (f == part && !installed) return@forEach
            f.deleteRecursively()
        }
    }

    private fun need(bytes: Long) {
        root.mkdirs()
        val left = space(root) - bytes - MARGIN
        if (left < 0) throw PackError(ScenePack.Why.SPACE, tr("手机空间不够，还差 {0} MB，清理一下再试", (-left / 1_000_000 + 1).toInt()))
    }

    /** 依次试这些地址，断点续传。第一个是 GitHub 直连：它说没有（404），镜像也不会有，不再往下试 */
    fun download(urls: List<String>, stop: () -> Boolean, progress: (Float, Boolean) -> Unit) {
        need((size - part.length()).coerceAtLeast(0) + size)
        if (part.length() == size) return
        var damaged = false
        urls.forEachIndexed { i, url ->
            if (stop()) return
            try {
                if (fetch(url, stop) { progress(it, i > 0) } || stop()) return
                damaged = true
            } catch (e: PackError) { throw e }
            catch (e: IOException) { if (stop()) return; need(size) }
        }
        throw if (damaged) PackError(ScenePack.Why.DAMAGED, tr("下载到的文件不对，已删除，请换个网络再试"))
        else PackError(ScenePack.Why.NET, tr("连不上下载服务器，已经下好的部分会留着，换个网络再接着下"))
    }

    /** 下完返回 true；对方给的不是这个文件（大小不对）返回 false */
    private fun fetch(url: String, stop: () -> Boolean, progress: (Float) -> Unit): Boolean {
        if (part.length() > size) part.delete()
        var have = part.length()
        val c = Updater.open(url, have)
        try {
            val code = c.responseCode
            if (code == 404 || code == 410) throw PackError(ScenePack.Why.NOT_PUBLISHED, tr("这个版本的场景资源还没有公开，暂时下载不了。如果你手里有资源包，可以点「从手机里选资源包」"))
            if (code == 416) { part.delete(); return false }
            if (code !in 200..299) throw IOException("$code")
            if (code != 206) have = 0
            val len = c.contentLengthLong
            if (len >= 0 && have + len != size) return false      // 镜像给了一张报错网页之类的
            RandomAccessFile(part, "rw").use { f ->
                f.setLength(have); f.seek(have)
                c.inputStream.use { input ->
                    val buf = ByteArray(128 * 1024); var done = have; var last = -1
                    while (true) {
                        if (stop()) return false
                        val n = input.read(buf); if (n < 0) break
                        if (done + n > size) { f.setLength(0); return false }
                        f.write(buf, 0, n); done += n
                        val pct = (done * 100 / size).toInt(); if (pct != last) { last = pct; progress(done.toFloat() / size) }
                    }
                    if (done < size) throw IOException("eof")
                }
            }
            return true
        } finally { c.disconnect() }
    }

    /** 把用户选的文件抄进来；比资源包大就不用抄完了 */
    fun receive(open: () -> InputStream): File {
        need(size * 2)
        val wrong = PackError(ScenePack.Why.WRONG_FILE, tr("这个文件不是当前版本要的场景资源包，应该叫 {0}", ScenePackInfo.NAME))
        try {
            val input = try { open() } catch (e: Exception) { throw PackError(ScenePack.Why.WRONG_FILE, tr("这个文件打不开，请重新选一次")) }
            input.use { s -> picked.outputStream().use { o ->
                val buf = ByteArray(128 * 1024); var done = 0L
                while (true) { val n = s.read(buf); if (n < 0) break; done += n; if (done > size) throw wrong; o.write(buf, 0, n) }
                if (done != size) throw wrong
            } }
            if (hash(picked) != sha) throw wrong
        } catch (e: Throwable) { picked.delete(); throw e }
        return picked
    }

    /** 核对 → 解到临时目录 → 改名。成功后删掉压缩包 */
    fun install(zip: File) {
        if (zip.length() != size || hash(zip) != sha) { zip.delete(); throw PackError(ScenePack.Why.DAMAGED, tr("场景资源没通过校验，已删除，请重新下载")) }
        need(size)
        tmp.deleteRecursively(); tmp.mkdirs()
        try {
            var n = 0
            ZipInputStream(zip.inputStream().buffered(1 shl 16)).use { z ->
                while (true) {
                    val e = z.nextEntry ?: break
                    if (!name.matches(e.name)) throw IOException(e.name)
                    File(tmp, e.name).outputStream().use { o -> z.copyTo(o, 1 shl 16); o.fd.sync() }
                    n++
                }
            }
            if (n != count) throw IOException("$n")
            File(tmp, OK).writeText(sha)
            home.deleteRecursively()
            if (!tmp.renameTo(home)) throw IOException("rename")
        } catch (e: Throwable) { tmp.deleteRecursively(); throw e }
        part.delete(); picked.delete()
    }

    private fun hash(f: File): String {
        val md = MessageDigest.getInstance("SHA-256")
        f.inputStream().use { s -> val b = ByteArray(256 * 1024); while (true) { val n = s.read(b); if (n < 0) break; md.update(b, 0, n) } }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    private companion object { const val OK = "ok"; const val MARGIN = 20_000_000L }
}
