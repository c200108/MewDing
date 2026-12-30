package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.ui.graphics.toArgb
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext
import com.mengding.app.logic.Legal
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

/** 我的 → 关于萌叮 → 开源许可：安装包里实际用到的开源项目、素材和它们的许可证 */
@Composable
fun LicensesPage() {
    PageScaffold(tr("开源许可")) {
        Text(tr("萌叮用到了下面这些开源项目和开源素材，感谢作者们。许可证全文可在各项目主页查看。"), fontSize = 13.sp, color = P.sub)
        Gap()
        LicenseGroup(tr("程序库"), listOf(
            Lic(tr("Kotlin 标准库"), "JetBrains", "Apache License 2.0", "kotlinlang.org"),
            Lic("kotlinx.serialization", "JetBrains", "Apache License 2.0", "github.com/Kotlin/kotlinx.serialization"),
            Lic(tr("Jetpack Compose（UI、Foundation、Material 3）"), tr("Google / Android 开源项目"), "Apache License 2.0", "developer.android.com/jetpack/compose"),
            Lic(tr("AndroidX Core、Activity、Lifecycle"), tr("Google / Android 开源项目"), "Apache License 2.0", "developer.android.com/jetpack/androidx"),
            Lic("Android Games Frame Pacing", "Google", "Apache License 2.0", "developer.android.com/games/sdk/frame-pacing"),
            Lic(tr("AndroidX Media3 ExoPlayer、Transformer、Effect（便签视频播放、分享时压缩视频）"), tr("Google / Android 开源项目"), "Apache License 2.0", "github.com/androidx/media"),
        ))
        LicenseGroup(tr("小游戏音乐与音效（CC0 公共领域）"), listOf(
            Lic("The Essential Retro Video Game Sound Effects Collection", "Juhani Junkala", "CC0 1.0", "opengameart.org"),
            Lic(tr("Cunning plan（萌宠吃豆背景音乐）"), "congusbongus", "CC0 1.0", "opengameart.org"),
            Lic(tr("The Arplands（萌叮大冒险背景音乐）"), "LordZintick", "CC0 1.0", "opengameart.org"),
            Lic(tr("8 Bit Concentration Loop（萌宠连连看背景音乐）"), "cosmac", "CC0 1.0", "opengameart.org"),
        ))
        LicenseGroup(tr("睡前声音（公有领域的实地录音，截取了 90 秒）"), listOf(
            Lic(tr("雨声：林间门廊的雨"), "richard90048", tr("公有领域"), "archive.org/details/aporee_21063_24472"),
            Lic(tr("海浪：长浪上岸"), "Felix Blume", tr("公有领域"), "archive.org/details/aporee_37577_43022"),
            Lic(tr("篝火：刚添了柴的营火"), "Matt Todd", tr("公有领域"), "archive.org/details/aporee_57170_65434"),
            Lic(tr("风声：沙漠风"), "andrea", tr("公有领域"), "archive.org/details/aporee_44293_50371"),
        ))
        LicenseGroup(tr("安装包里的字体"), listOf(
            Lic(tr("缝合像素字体 Fusion Pixel（换场景时的地名，只留了用到的字）"), "TakWolf", "SIL Open Font License 1.1", "github.com/TakWolf/fusion-pixel-font"),
            Lic(tr("方舟像素字体 Ark Pixel Font（欢迎页木牌上的字，已画成图片）"), "TakWolf", "SIL Open Font License 1.1", "github.com/TakWolf/ark-pixel-font"),
        ))
        LicenseGroup(tr("可选下载的显示字体（用户选择后才联网下载，不在安装包内）"), listOf(
            Lic(tr("站酷快乐体 ZCOOL KuaiLe"), tr("站酷"), "SIL Open Font License 1.1", "github.com/googlefonts/zcool-kuaile"),
            Lic(tr("目哉像素体 MuzaiPixel"), "DWNfonts", "SIL Open Font License 1.1", "github.com/DWNfonts/MuzaiPixel"),
            Lic(tr("得意黑 Smiley Sans"), "atelier-anchor", "SIL Open Font License 1.1", "github.com/atelier-anchor/smiley-sans"),
            Lic(tr("霞鹜文楷 LXGW WenKai"), "LXGW", "SIL Open Font License 1.1", "github.com/lxgw/LxgwWenKai"),
            Lic(tr("站酷小薇 LOGO 体 ZCOOL XiaoWei"), tr("站酷"), "SIL Open Font License 1.1", "github.com/google/fonts"),
            Lic(tr("站酷庆科黄油体 ZCOOL QingKe HuangYou"), tr("站酷"), "SIL Open Font License 1.1", "github.com/google/fonts"),
            Lic(tr("未来荧黑 Glow Sans"), "welai", "SIL Open Font License 1.1", "github.com/welai/glow-sans"),
            Lic(tr("寒蝉团圆体 ChillReunion"), tr("寒蝉 Warren2060"), "SIL Open Font License 1.1", "github.com/Warren2060/ChillReunion"),
            Lic(tr("悠哉字体 Yozai"), "LXGW", "SIL Open Font License 1.1", "github.com/lxgw/yozai-font"),
            Lic(tr("小赖字体 Xiaolai"), "LXGW", "SIL Open Font License 1.1", "github.com/lxgw/kose-font"),
            Lic(tr("方舟像素字体 Ark Pixel Font"), "TakWolf", "SIL Open Font License 1.1", "github.com/TakWolf/ark-pixel-font"),
        ))
        LicenseGroup(tr("其他"), listOf(
            Lic(tr("首页场景引擎 Unity"), "Unity Technologies", tr("Unity 软件条款（商业引擎，非开源）"), "unity.com/legal"),
        ))
    }
}

private data class Lic(val name: String, val author: String, val license: String, val site: String)

@Composable
private fun LicenseGroup(title: String, items: List<Lic>) {
    SectionTitle(title)
    MCard {
        items.forEachIndexed { i, l ->
            if (i > 0) Gap(10.dp)
            Text(l.name, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = P.ink)
            Text("${l.author} · ${l.license}", fontSize = 12.sp, color = P.sub)
            Text(l.site, fontSize = 12.sp, color = P.mintDeep)
        }
    }
}

/** 我的 → 关于萌叮 → 用户服务协议 */
@Composable
fun TermsPage() {
    PageScaffold(tr("用户服务协议")) { TermsBody() }
}

/** 我的 → 关于萌叮 → 隐私政策：assets/legal/privacy.html 静态网页（docs/legal/privacy.html 是同一份，以后挂成公开链接） */
@Composable
fun PrivacyPolicyPage() {
    androidx.compose.foundation.layout.Column(
        Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding()
    ) {
        MdTopBar(tr("隐私政策"), { Nav.back() })
        PrivacyWebView(Modifier.fillMaxSize())
    }
}

private fun hex(c: androidx.compose.ui.graphics.Color) = "#%06X".format(c.toArgb() and 0xFFFFFF)

/**
 * 本地静态网页：禁用 JS、禁止联网加载任何资源；网页里的外链交给系统浏览器打开。
 * 打开前把当前界面风格的颜色和深浅色注入进去，四种风格看起来都和 App 一致。
 */
@Composable
fun PrivacyWebView(modifier: Modifier = Modifier) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val bg = P.cream; val ink = P.ink; val sub = P.sub; val line = P.line; val accent = P.mintDeep
    val card = mdSurface()
    val dark = androidx.compose.foundation.isSystemInDarkTheme()
    val html = androidx.compose.runtime.remember(bg, ink, sub, line, accent, card, dark) {
        val raw = runCatching { ctx.assets.open(if (com.mengding.app.AppLang.current == com.mengding.app.AppLang.EN) "legal/privacy_en.html" else "legal/privacy.html").bufferedReader().use { it.readText() } }
            .getOrDefault(tr("<p>隐私政策加载失败</p>"))
        val vars = "<style>:root,:root[data-theme]{--bg:${hex(bg)};--card:${hex(card)};--ink:${hex(ink)};--sub:${hex(sub)};" +
            "--line:${hex(line)};--accent:${hex(accent)};}</style>"
        raw.replaceFirst(Regex("<html lang=\"([^\"]*)\">"), "<html lang=\"\$1\" data-theme=\"${if (dark) "dark" else "light"}\">")
            .replaceFirst("</head>", "$vars</head>")
    }
    androidx.compose.ui.viewinterop.AndroidView(
        factory = { c ->
            android.webkit.WebView(c).apply {
                setBackgroundColor(bg.toArgb())
                settings.javaScriptEnabled = false
                settings.blockNetworkLoads = true
                settings.allowFileAccess = false
                settings.allowContentAccess = false
                settings.setGeolocationEnabled(false)
                webViewClient = object : android.webkit.WebViewClient() {
                    override fun shouldOverrideUrlLoading(v: android.webkit.WebView, req: android.webkit.WebResourceRequest): Boolean {
                        val u = req.url
                        if (u.scheme == "http" || u.scheme == "https" || u.scheme == "mailto") {
                            runCatching { c.startActivity(android.content.Intent(android.content.Intent.ACTION_VIEW, u)) }
                            return true
                        }
                        return u.fragment == null   // 页内目录跳转（#s1）放行，其他一律拦下
                    }
                }
                loadDataWithBaseURL("file:///android_asset/legal/", html, "text/html", "utf-8", null)
            }
        },
        update = { w ->
            if (w.tag != html) { w.tag = html; w.setBackgroundColor(bg.toArgb()); w.loadDataWithBaseURL("file:///android_asset/legal/", html, "text/html", "utf-8", null) }
        },
        modifier = modifier,
    )
}

@Composable
fun ColumnScope.TermsBody() {
    Text(tr("更新日期：{0}　生效日期：{1}", Legal.UPDATED, Legal.EFFECTIVE), fontSize = 12.sp, color = P.sub)
    Gap()
    TermsSection(tr("一、协议双方"), listOf(
        tr("本协议是你与萌叮开发者（{0}以下简称「我们」）之间关于使用萌叮软件的约定。", if (Legal.DEVELOPER.isBlank()) "" else Legal.DEVELOPER + tr("，")),
        tr("请你在使用前仔细阅读本协议和《隐私政策》。你点「同意并继续」即表示已阅读并同意；如果不同意，可以点「不同意」，萌叮会退出且不会收集任何信息。"),
        tr("未满 14 周岁的未成年人，请在父母或其他监护人陪同下阅读，并在监护人同意后使用。"),
    ))
    TermsSection(tr("二、关于本软件"), listOf(
        tr("萌叮是一款陪伴你按时喝水、吃饭、睡觉的桌面宠物软件，包括提醒、宠物养成、便签、经期记录、小游戏等功能。"),
        tr("本软件目前为早期版本，功能和内容可能随版本调整。"),
    ))
    TermsSection(tr("三、账号与注销"), listOf(
        tr("萌叮不需要注册，也不需要手机号或第三方账号登录。你的「账号」就是这台手机上的本机档案（昵称、宠物、记录、设置）。"),
        tr("你可以随时在「我的 → 隐私与数据 → 注销账号」注销。注销会彻底删除本机全部数据，并停止所有提醒和常驻服务，删除后无法恢复。"),
        tr("萌叮目前没有服务器，云端不保存你的任何数据，注销后无需另外处理云端。如以后上线云同步，会另行征得你的同意，注销时一并删除云端数据。"),
    ))
    TermsSection(tr("四、你的数据"), listOf(
        tr("你的记录（喝水、吃饭、睡觉、经期、便签等）只保存在你的手机上，不会上传。卸载软件、清除数据或注销账号后将无法恢复，请按需使用「备份」功能。"),
        tr("具体收集了什么、怎么用、怎么保护，见《隐私政策》。"),
    ))
    TermsSection(tr("五、原创素材的版权"), listOf(
        tr("本项目中的原创素材，包括但不限于宠物形象与动画、场景地图与美术、界面图标、服装道具、背景音乐、文案与软件代码，版权归萌叮开发者所有。"),
        tr("未经书面许可，任何人不得复制、修改、提取、传播或用于商业用途，也不得将这些素材用于训练模型或二次发布。如需使用，请先通过「关于萌叮 → 联系作者」取得许可。"),
        tr("本软件中使用的第三方开源项目和开源素材，按其各自的开源许可使用，详见「开源许可」页面。"),
    ))
    TermsSection(tr("六、使用规范"), listOf(
        tr("请合法使用本软件，不得对本软件进行反向工程、破解、植入恶意代码，或利用本软件从事违法违规活动。"),
    ))
    TermsSection(tr("七、免责说明"), listOf(
        tr("经期预测、健康提醒仅供参考，不构成医疗建议；身体不适请及时就医。"),
        tr("因手机系统省电、权限关闭等原因导致的提醒延迟或失效，我们会尽力改进，但不承担由此产生的责任。"),
    ))
    TermsSection(tr("八、协议的变更"), listOf(
        tr("本协议可能随版本更新而调整。有实质变化时，你下次打开萌叮会再次弹窗请你确认，同意后才能继续使用。"),
    ))
    TermsSection(tr("九、联系我们"), Legal.CONTACTS.map { (k, v) -> tr("{0}：{1}", k, v) })
}

@Composable
private fun TermsSection(title: String, lines: List<String>) {
    SectionTitle(title)
    MCard {
        lines.forEachIndexed { i, t ->
            if (i > 0) Gap(8.dp)
            Text(t, fontSize = 13.sp, color = P.ink, modifier = Modifier.padding(vertical = 1.dp))
        }
    }
}

/** 闪退记录：先看内容，再由用户自己选发给谁 */
@Composable
fun CrashLogCard() {
    val ctx = LocalContext.current
    var report by remember { mutableStateOf<String?>(null) }
    MCard(padding = 12.dp) {
        NavRow(Ic.Shield, tr("崩溃记录"), tr("查看、导出或清空。只存在这台手机上，不会自动发送")) {
            report = com.mengding.app.logic.CrashLog.report(ctx) ?: run { MdToasts.show(tr("没有闪退记录，真好")); null }
        }
    }
    report?.let { text ->
        AlertDialog(
            onDismissRequest = { report = null },
            title = { Text(tr("崩溃记录")) },
            text = {
                Column(Modifier.heightIn(max = 320.dp).verticalScroll(rememberScrollState())) {
                    Text(tr("里面有手机型号、系统版本、闪退时间和代码位置，没有你的记录和便签。"), fontSize = 13.sp, color = P.sub)
                    Gap(8.dp)
                    Text(text, fontSize = 11.sp, color = P.ink)
                }
            },
            confirmButton = {
                TextButton({
                    val send = android.content.Intent(android.content.Intent.ACTION_SEND).setType("text/plain")
                        .putExtra(android.content.Intent.EXTRA_SUBJECT, tr("萌叮闪退记录")).putExtra(android.content.Intent.EXTRA_TEXT, text)
                    runCatching { ctx.startActivity(android.content.Intent.createChooser(send, tr("发给"))) }
                    report = null
                }) { Text(tr("选择发给谁")) }
            },
            dismissButton = {
                TextButton({ com.mengding.app.logic.CrashLog.clear(ctx); report = null; MdToasts.show(tr("已经清空")) }) { Text(tr("清空")) }
                TextButton({ report = null }) { Text(tr("取消")) }
            },
        )
    }
}

/** 我的 → 关于萌叮 → 联系作者（联系方式集中在 Legal.CONTACTS） */
@Composable
fun ContactPage() {
    PageScaffold(tr("联系作者")) {
        Text(tr("有问题反馈、个人信息相关请求、合作或想使用本项目原创素材，都可以通过下面的方式联系作者。"), fontSize = 13.sp, color = P.sub)
        Gap()
        MCard {
            Legal.CONTACTS.filter { it.second.isNotBlank() }.forEachIndexed { i, (k, v) ->
                if (i > 0) Gap(10.dp)
                Text(k, fontSize = 12.sp, color = P.sub)
                Text(v, fontSize = 15.sp, fontWeight = FontWeight.Bold, color = P.ink)
            }
        }
        Gap()
        CrashLogCard()
        Gap()
        Text(tr("申请使用原创素材时，请说明用途和使用范围；未经许可请勿使用，详见「用户服务协议」。"), fontSize = 12.sp, color = P.sub)
    }
}
