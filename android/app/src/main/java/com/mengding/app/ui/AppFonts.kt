package com.mengding.app.ui

import com.mengding.app.logic.tr

import android.content.Context
import android.graphics.Typeface
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import java.util.zip.ZipInputStream

/**
 * 显示字体（我的 → 显示字体）。字体**不打进安装包**：用户选了哪个才联网下载，存在 App 私有目录 files/fonts/，
 * 卸载萌叮时系统会一起删掉。全部是可以随软件分发的开源字体（SIL OFL 1.1），下载地址优先用国内能访问的 jsDelivr 镜像，
 * 不通再试作者的 GitHub。镜像上的文件钉死版本并核对 SHA-256；最后再确认能当字体打开，不行就删掉。
 * 得意黑、霞鹜文楷在 GitHub 之外没有官方镜像，用的是 npm 上 @fontpkg 重新打包的同一字体（OFL 允许再分发），固定版本 + 校验。
 */
object AppFonts {
    /** 一个下载地址；sha256 不为空时，下下来的文件必须和它一致（镜像上的文件钉死版本 + 校验，防止被换掉） */
    /** entry：压缩包里要哪个文件（按文件名结尾匹配）；null = 第一个 .ttf / .otf */
    data class Src(val url: String, val sha256: String? = null, val entry: String? = null) {
        val zipped get() = url.endsWith(".zip")
    }

    /** GitHub Releases 上的文件：先直连，不通再走加速镜像（和在线更新同一组镜像） */
    private fun release(url: String, sha256: String? = null, entry: String? = null) =
        listOf(Src(url, sha256, entry)) + com.mengding.app.logic.Updater.mirrorPrefixes.map { Src(it + url, sha256, entry) }

    /** Google Fonts 仓库里的字体（钉死提交），jsDelivr 优先 */
    private const val GF = "86aced91de05cd4f96a06838124cca45be337b2b"
    private fun googleFont(path: String, sha256: String) = listOf(
        Src("https://cdn.jsdelivr.net/gh/google/fonts@$GF/ofl/$path", sha256),
        Src("https://raw.githubusercontent.com/google/fonts/$GF/ofl/$path", sha256),
    )

    data class Option(
        val key: String, val name: String, val desc: String, val sizeMb: Double,
        val srcs: List<Src>, val author: String = "",
    )

    // 地址顺序：先走国内能访问的 jsDelivr 镜像（钉死版本 + SHA-256），不通再试作者的 GitHub 官方发布
    val all = listOf(
        Option("system", tr("系统默认"), tr("手机自带的字体，不用下载"), 0.0, emptyList()),
        Option("kuaile", tr("站酷快乐体"), tr("圆乎乎、很可爱的字"), 1.5, listOf(
            Src("https://cdn.jsdelivr.net/gh/googlefonts/zcool-kuaile@577cd45e035fa0cd27f74579de6ff47db62fde8c/fonts/ttf/ZCOOLKuaiLe-Regular.ttf",
                "812a6fc1fe54b6d73a419245c32dfeba8aa33104d5be90d1cf6af082007cb71d"),
            Src("https://raw.githubusercontent.com/googlefonts/zcool-kuaile/577cd45e035fa0cd27f74579de6ff47db62fde8c/fonts/ttf/ZCOOLKuaiLe-Regular.ttf",
                "812a6fc1fe54b6d73a419245c32dfeba8aa33104d5be90d1cf6af082007cb71d"),
        ), tr("站酷 · ZCOOL KuaiLe Project Authors")),
        Option("muzai", tr("目哉像素体"), tr("和像素宠物一个风格的像素字"), 4.0, listOf(
            Src("https://cdn.jsdelivr.net/gh/DWNfonts/MuzaiPixel@2.0.20260705/MZPXorig.ttf",
                "e07ef0f7b26991436f600e414ee5286164bd5ea1d779eb8914975d69af23e6f8"),
            Src("https://raw.githubusercontent.com/DWNfonts/MuzaiPixel/main/MZPXorig.ttf"),
        ), tr("目哉 · MuzaiPixel")),
        Option("smiley", tr("得意黑"), tr("有个性的斜体黑体，适合喜欢标题风的人"), 2.6, listOf(
            Src("https://cdn.jsdelivr.net/npm/@fontpkg/smiley-sans@2.0.4/SmileySans-Oblique.ttf",
                "b447d7e781f08bc95c4c9f23ba71ed2b8ebb639aa7184485c71c4ca5afcd25c4"),
            Src("https://github.com/atelier-anchor/smiley-sans/releases/download/v2.0.1/smiley-sans-v2.0.1.zip"),
        ), "atelier-anchor · Smiley Sans"),
        Option("wenkai", tr("霞鹜文楷"), tr("清秀的手写楷书，字最全，文件也最大"), 24.7, listOf(
            Src("https://cdn.jsdelivr.net/npm/@fontpkg/lxgw-wen-kai@1.520.0/LXGWWenKai-Regular.ttf",
                "8d6ba638ac9553413354cfaab97637c1cd778444e259441ea1e5f8fb2c697fba"),
            Src("https://github.com/lxgw/LxgwWenKai-Lite/releases/download/v1.522/LXGWWenKaiLite-Regular.ttf"),
        ), tr("落霞孤鹜 · LXGW WenKai")),
        Option("glow", tr("未来荧黑"), tr("圆润清新的黑体"), 9.1, listOf(
            Src("https://cdn.jsdelivr.net/npm/@fontpkg/glow-sans-sc@0.93.2/GlowSansSC-Normal-Regular.otf",
                "ca7d34947401b2fa6dd4fd46676d970a8cc47a40ee60c022eb7dd5068bee67ff"),
        ) + release("https://github.com/welai/glow-sans/releases/download/v0.93/GlowSansSC-Normal-v0.93.zip", entry = "GlowSansSC-Normal-Regular.otf"),
            "welai · Glow Sans"),
        Option("xiaowei", tr("站酷小薇 LOGO 体"), tr("文艺清新的标题字"), 6.3,
            googleFont("zcoolxiaowei/ZCOOLXiaoWei-Regular.ttf", "a42b620140f493db42f741351dfbf343c0936d58588ee8004b8b2a218d997ff1"),
            tr("站酷 · ZCOOL XiaoWei")),
        Option("huangyou", tr("站酷庆科黄油体"), tr("圆胖可爱的标题字"), 8.3,
            googleFont("zcoolqingkehuangyou/ZCOOLQingKeHuangYou-Regular.ttf", "54f0c0df4308cd74cd0f2fd3494ae054dbc4a1fd6fa7d71f4807eb4cdd8b4136"),
            tr("站酷 · ZCOOL QingKe HuangYou")),
        Option("chill", tr("寒蝉团圆体"), tr("软萌的圆体"), 4.1,
            release("https://github.com/Warren2060/ChillReunion/releases/download/v2.700/ChillReunion_v2.7.zip",
                "f130556ff14434fe2180fb8b070bad05e89f0736abdf11dc425a434ac4d30460", "ChillReunion_Round.otf"),
            tr("寒蝉 · ChillReunion")),
        Option("yozai", tr("悠哉字体"), tr("圆润的手写感"), 15.6,
            release("https://github.com/lxgw/yozai-font/releases/download/v0.868/Yozai-Regular.ttf",
                "25071998a0fe6a72f54c235e714986d259633e5ff670b1a2b5e264387f3316ac"),
            tr("落霞孤鹜 · Yozai")),
        Option("xiaolai", tr("小赖字体"), tr("活泼的手写体，文件很大"), 22.2,
            release("https://github.com/lxgw/kose-font/releases/download/v3.126/Xiaolai-Regular.ttf",
                "e2f68daf0e72777a8cf58bc83de1b98634b251e537ddbfca24b0ae50d1802da2"),
            tr("落霞孤鹜 · Xiaolai")),
        Option("ark", tr("方舟像素 12px"), tr("清晰的像素字，适合像素风（压缩包，解压后约 5MB）"), 37.2,
            release("https://github.com/TakWolf/ark-pixel-font/releases/download/2026.10.25/ark-pixel-font-12px-proportional-ttf-v2026.10.25.zip",
                "2a422d233e07c8ee8fce9341946c3309d68007930fa979ec56f50fb0dcc5416f", "ark-pixel-12px-proportional-zh_hans.ttf"),
            "TakWolf · Ark Pixel Font"),
    )

    fun of(key: String) = all.firstOrNull { it.key == key } ?: all[0]

    private fun dir(ctx: Context) = File(ctx.filesDir, "fonts").also { it.mkdirs() }
    fun file(ctx: Context, key: String) = File(dir(ctx), "$key.ttf")
    /** 已下载并且能当字体打开。打不开的（比如旧版本下载到一半被打断留下的半截文件）直接删掉，免得预览时把界面弄崩 */
    fun has(ctx: Context, key: String): Boolean {
        if (key == "system") return true
        val f = file(ctx, key)
        if (!f.exists() || f.length() <= 10_000) return false
        val sig = "${f.length()}-${f.lastModified()}"
        checked[key]?.let { if (it.first == sig) return it.second }
        val ok = loadable(f)
        if (!ok) f.delete()
        checked[key] = sig to ok
        return ok
    }
    private val checked = java.util.concurrent.ConcurrentHashMap<String, Pair<String, Boolean>>()

    /** 和 Compose 加载字体文件用同一种方式（Typeface.Builder）：打不开时 build() 返回 null，不会悄悄换成默认字体 */
    private fun loadable(f: File) = runCatching { Typeface.Builder(f).build() != null }.getOrDefault(false)

    /** 当前用的字体（Compose）；null = 系统默认 */
    val family = MutableStateFlow<FontFamily?>(null)
    /** 当前用的字体（原生画布：桌面宠物气泡、游戏飘字）；null = 系统默认 */
    @Volatile var typeface: Typeface? = null
        private set
    private var loadedKey: String? = null

    /** 按设置加载字体；文件不在了就退回系统默认 */
    @Synchronized
    fun load(ctx: Context) {
        val key = Store.cfg.settings.fontKey
        if (key == loadedKey) return
        loadedKey = key
        if (key == "system" || !has(ctx, key)) { family.value = null; typeface = null; return }
        val f = file(ctx, key)
        runCatching {
            typeface = Typeface.createFromFile(f)
            family.value = FontFamily(Font(f))
        }.onFailure { family.value = null; typeface = null }
    }

    /** 下载一个字体；progress 0~1。返回错误说明，成功返回 null */
    suspend fun download(ctx: Context, o: Option, progress: (Float) -> Unit): String? = withContext(Dispatchers.IO) {
        val target = file(ctx, o.key)
        val tmp = File(dir(ctx), "${o.key}.part")
        var lastErr = tr("网络不通")
        for (src in o.srcs) {
            try {
                val c = (URL(src.url).openConnection() as HttpURLConnection).apply {
                    connectTimeout = 10_000; readTimeout = 30_000; instanceFollowRedirects = true
                }
                if (c.responseCode !in 200..299) { lastErr = tr("服务器返回 {0}", c.responseCode); c.disconnect(); continue }
                val total = c.contentLengthLong.takeIf { it > 0 } ?: (o.sizeMb * 1_000_000).toLong()
                c.inputStream.use { input ->
                    tmp.outputStream().use { out ->
                        val buf = ByteArray(64 * 1024)
                        var done = 0L
                        while (true) {
                            val n = input.read(buf)
                            if (n < 0) break
                            out.write(buf, 0, n); done += n
                            progress((done.toFloat() / total).coerceIn(0f, 1f))
                        }
                    }
                }
                c.disconnect()
                // 解压、校验都在临时文件上做，全部通过才改名成正式文件：
                // 字体页会预览已下载的字体，半截文件被拿去预览会让界面崩掉
                val unz = File(dir(ctx), "${o.key}.unz")
                val cand = if (src.zipped) {
                    // 压缩包里挑指定的那个字体文件（没指定就挑第一个 .ttf / .otf；跳过 __MACOSX 里的元数据）
                    var ok = false
                    ZipInputStream(tmp.inputStream()).use { z ->
                        while (true) {
                            val e = z.nextEntry ?: break
                            val n = e.name
                            val want = src.entry?.let { n.endsWith(it) } ?: n.lowercase().let { it.endsWith(".ttf") || it.endsWith(".otf") }
                            if (!e.isDirectory && want && !n.contains("__MACOSX")) {
                                unz.outputStream().use { z.copyTo(it) }
                                ok = true; break
                            }
                        }
                    }
                    tmp.delete()
                    if (!ok) { unz.delete(); lastErr = tr("压缩包里没有字体"); continue }
                    unz
                } else tmp
                // 校验：镜像上的文件要和记下的 SHA-256 一致
                val want = src.sha256
                if (want != null && sha256(cand) != want) { cand.delete(); lastErr = tr("下载的文件校验不对"); continue }
                // 校验：能当字体打开才算下好
                val good = loadable(cand) && cand.length() > 10_000
                if (!good) { cand.delete(); lastErr = tr("下载的文件不是可用的字体"); continue }
                target.delete()
                if (!cand.renameTo(target)) { cand.delete(); lastErr = tr("保存字体失败"); continue }
                return@withContext null
            } catch (e: Exception) {
                lastErr = tr("下载失败：{0}", e.javaClass.simpleName)
                tmp.delete(); File(dir(ctx), "${o.key}.unz").delete()
            }
        }
        lastErr
    }

    private fun sha256(f: File): String {
        val md = java.security.MessageDigest.getInstance("SHA-256")
        f.inputStream().use { ins ->
            val b = ByteArray(64 * 1024)
            while (true) { val n = ins.read(b); if (n < 0) break; md.update(b, 0, n) }
        }
        return md.digest().joinToString("") { "%02x".format(it) }
    }

    fun delete(ctx: Context, key: String) {
        if (key == "system") return
        file(ctx, key).delete()
        if (Store.cfg.settings.fontKey == key) Store.update { it.copy(settings = it.settings.copy(fontKey = "system")) }
        loadedKey = null
        load(ctx)
    }

    fun use(ctx: Context, key: String) {
        Store.update { it.copy(settings = it.settings.copy(fontKey = key)) }
        loadedKey = null
        load(ctx)
    }
}

/** 字号档位（4.0.20）：在系统字号上再乘的倍数，存在 settings.fontScale；标准 = 1 = 原来的字号 */
object FontSizes {
    data class Level(val scale: Float, val name: String)
    val levels = listOf(Level(0.9f, tr("小")), Level(1f, tr("标准")), Level(1.12f, tr("大")), Level(1.25f, tr("特大")))
    const val MIN = 0.9f
    const val MAX = 1.25f
    /** 读到坏值（老版本没有这个字段会是默认 1；手改配置可能是 0 或很大）时夹到范围内 */
    fun clamp(v: Float): Float = if (v.isNaN() || v <= 0f) 1f else v.coerceIn(MIN, MAX)
    fun nameOf(v: Float): String = levels.minByOrNull { kotlin.math.abs(it.scale - clamp(v)) }!!.name
}

/** 我的 → 显示字体：先选字号，再选一种字体（没下载的点一下联网下载） */
@Composable
fun FontPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val scope = rememberCoroutineScope()
    val progress = remember { mutableStateMapOf<String, Float>() }
    // 删除字体后让列表刷新
    var ver by remember { androidx.compose.runtime.mutableIntStateOf(0) }
    PageScaffold(tr("显示字体")) {
        Text(tr("字号"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
        Gap(6.dp)
        val cur = FontSizes.clamp(cfg.settings.fontScale)
        androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth()) {
            FontSizes.levels.forEachIndexed { i, lv ->
                val on = kotlin.math.abs(lv.scale - cur) < 0.01f
                Column(
                    Modifier.weight(1f).padding(end = if (i < FontSizes.levels.lastIndex) 8.dp else 3.dp, bottom = 3.dp)
                        .mdTile(on, radius = 16.dp)
                        .clickable { Store.update { it.copy(settings = it.settings.copy(fontScale = lv.scale)) } }
                        .padding(vertical = 10.dp),
                    horizontalAlignment = androidx.compose.ui.Alignment.CenterHorizontally,
                ) {
                    // 档位按钮上的字不跟着放大（不然「特大」档按钮自己会挤爆），用固定像素大小示意
                    Text("A", fontSize = (15f * lv.scale / cur).sp, fontWeight = FontWeight.Bold, color = if (on) tagInk() else P.ink, maxLines = 1)
                    Text(lv.name, fontSize = (12f / cur).sp, color = if (on) tagInk() else P.sub, maxLines = 1)
                }
            }
        }
        Gap(6.dp)
        Text(tr("当前「{0}」：全 App 的文字按这个大小显示（在手机系统字号的基础上再调）。", FontSizes.nameOf(cur)), fontSize = 13.sp, color = P.sub)
        Gap()
        Text(tr("字体"), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
        Gap(6.dp)
        Text(tr("全 App 的文字都会换成选中的字体。字体不在安装包里：选了哪个才联网下载，存在萌叮自己的目录里，卸载萌叮会一起删掉。"),
            fontSize = 13.sp, color = P.sub)
        Gap()
        AppFonts.all.forEach { o ->
            @Suppress("UNUSED_EXPRESSION") ver
            val has = AppFonts.has(ctx, o.key)
            val using = cfg.settings.fontKey == o.key || (o.key == "system" && !AppFonts.has(ctx, cfg.settings.fontKey))
            val prev = remember(o.key, has) {
                if (o.key == "system" || !has) null else runCatching { FontFamily(Font(AppFonts.file(ctx, o.key))) }.getOrNull()
            }
            Column(
                Modifier.fillMaxWidth().padding(bottom = 10.dp, end = 3.dp).mdTile(using, radius = 20.dp).padding(14.dp),
            ) {
                HRow {
                    Column(Modifier.weight(1f)) {
                        Text(o.name, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                        Text(o.desc + if (o.sizeMb > 0) " · ${o.sizeMb}MB" else "", fontSize = 12.sp, color = P.sub)
                    }
                    val p = progress[o.key]
                    when {
                        p != null -> Text(tr("下载中 {0}%", (p * 100).toInt()), fontSize = 13.sp, color = P.mintDeep)
                        using -> Text(tr("正在使用"), fontSize = 13.sp, color = tagInk(), fontWeight = FontWeight.SemiBold)
                        has -> PrimaryButton(tr("使用")) { AppFonts.use(ctx, o.key); toast(tr("已换成「{0}」", o.name)) }
                        else -> GhostButton(tr("下载")) {
                            progress[o.key] = 0f
                            scope.launch {
                                val err = AppFonts.download(ctx, o) { v -> progress[o.key] = v }
                                progress.remove(o.key)
                                if (err == null) { AppFonts.use(ctx, o.key); toast(tr("「{0}」下载好了，已经换上", o.name)) }
                                else toast(err + tr("，可以换个网络再试"))
                            }
                        }
                    }
                }
                progress[o.key]?.let { v ->
                    Gap(6.dp)
                    MdProgressBar(v)
                }
                Gap(8.dp)
                Text(tr("萌叮 · 今天也要好好喝水呀 123"), fontSize = 18.sp, color = if (has) P.ink else P.sub,
                    fontFamily = prev ?: FontFamily.Default)
                if (!has && o.key != "system") Text(tr("（下载后显示这款字体的样子）"), fontSize = 11.sp, color = P.sub)
                if (has && o.key != "system") {
                    Gap(4.dp)
                    HRow {
                        Text(o.author, Modifier.weight(1f), fontSize = 11.sp, color = P.sub)
                        Text(tr("删除"), Modifier.clip(RoundedCornerShape(8.dp))
                            .clickable { AppFonts.delete(ctx, o.key); ver++; toast(tr("已删除「{0}」", o.name)) }
                            .padding(horizontal = 8.dp, vertical = 4.dp), fontSize = 12.sp, color = P.danger)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
        Text(tr("以上字体都是开源字体（SIL Open Font License 1.1），可以免费使用；从作者的 GitHub、jsDelivr 或下载加速镜像下载，下完会校验文件。"),
            fontSize = 11.sp, color = P.sub)
    }
}
