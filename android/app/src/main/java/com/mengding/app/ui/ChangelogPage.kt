package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.BuildConfig
import com.mengding.app.data.Store
import com.mengding.app.logic.Changelog

/** 关于萌叮 → 更新日志：从新到旧，内容随安装包，不联网也能看 */
@Composable
fun ChangelogPage() {
    val ctx = LocalContext.current
    val list = remember { Changelog.load(ctx) }
    PageScaffold(tr("更新日志")) {
        if (list.isEmpty()) MdEmpty(tr("还没有更新日志"), Modifier.padding(top = 48.dp)) else Gap(10.dp)
        val current = Changelog.of(list, BuildConfig.VERSION_NAME)
        list.forEach { e ->
            MCard {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(e.version, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    if (e == current) Text(tr("当前版本"), Modifier.padding(start = 8.dp), fontSize = 12.sp, color = P.mintDeep)
                    Text(e.date, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = androidx.compose.ui.text.style.TextAlign.End)
                }
                Gap(8.dp)
                MarkdownView(e.body, baseSize = 14)
            }
            Gap(14.dp)
        }
    }
}

/** 换了版本但没有说明可弹（test1 升 test2、这一版没写日志）：直接记下新版本号，风格、立体场景的弹窗都等它 */
internal fun nothingToShow(log: List<Changelog.Entry>, now: String, seen: String) = seen != now && Changelog.toShow(log, now, seen, true).isEmpty()

/** 更新后第一次打开，弹一次：上次看过的版本之后都更新了什么，跳着升级也不漏 */
@Composable
fun WhatsNewDialog() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val damage by Store.damage.collectAsState()
    val now = BuildConfig.VERSION_NAME
    val onboarded = cfg.profile.onboarded
    fun seen() = Store.update { it.copy(seenVersion = now) }
    // 新装的用户：引导时就记下现在的版本，走完引导不会弹
    LaunchedEffect(onboarded) { if (!onboarded && cfg.seenVersion != now) seen() }
    if (!onboarded || cfg.seenVersion == now) return
    // 数据恢复的提示、徽章动画先放完
    if (damage != null || BadgeFx.queue.isNotEmpty()) return
    val log = remember { Changelog.load(ctx) }
    if (nothingToShow(log, now, cfg.seenVersion)) { LaunchedEffect(now) { seen() }; return }
    val list = Changelog.toShow(log, now, cfg.seenVersion, true)
    if (list.isEmpty()) return
    MdDialog(
        onDismissRequest = { seen() },
        title = { Text(if (list.size == 1) tr("{0} 更新内容", list[0].version) else tr("更新内容")) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                list.forEachIndexed { i, e ->
                    if (list.size > 1) Text(e.version, Modifier.padding(top = if (i == 0) 0.dp else 14.dp, bottom = 4.dp), fontSize = 16.sp, fontWeight = FontWeight.Bold, color = P.mintDeep)
                    MarkdownView(e.body, baseSize = 15)
                }
            }
        },
        confirmButton = { TextButton({ seen() }) { Text(tr("知道了")) } },
    )
}
