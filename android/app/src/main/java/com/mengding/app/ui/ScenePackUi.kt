package com.mengding.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.ScenePack
import com.mengding.app.logic.ScenePack.State
import com.mengding.app.logic.ScenePack.Why
import com.mengding.app.logic.ScenePackInfo
import com.mengding.app.logic.tr

/** 立体场景资源包的弹窗：放在 App 最外层，哪一页都能打开；关掉弹窗下载照样继续 */
object ScenePackPanel { var open by mutableStateOf(false) }

@Composable
fun ScenePackDialog() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val damage by Store.damage.collectAsState()
    val state by ScenePack.state.collectAsState()
    val toast = toaster()
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri -> if (uri != null) ScenePack.import(ctx, uri) }

    // 更新上来、原来在用立体场景的：前面的说明都看完了，在首页问一次
    val calm = cfg.profile.onboarded && damage == null && BadgeFx.queue.isEmpty() && cfg.styleShop?.notice != true &&
        cfg.seenVersion == com.mengding.app.BuildConfig.VERSION_NAME && Nav.stack.isEmpty() && Nav.tab == "home"
    val ask = calm && com.mengding.app.unity.UnityHost.supported && ScenePack.shouldAsk(cfg.settings.home3d, state == State.Ready || state == State.Installing, cfg.settings.sceneAsked)
    LaunchedEffect(ask) {
        if (ask) { ScenePackPanel.open = true; Store.update { it.copy(settings = it.settings.copy(sceneAsked = ScenePackInfo.VERSION)) } }
    }
    // 装好了：不管弹窗开没开都说一声（刚打开 App 时本来就装着的不说）
    var working by remember { mutableStateOf(false) }
    LaunchedEffect(state) {
        when (val s = state) {
            is State.Downloading, State.Installing -> working = true
            State.Ready -> { if (working) toast(tr("立体场景装好了，首页已经换上")); working = false; ScenePackPanel.open = false }
            is State.Failed -> { if (working && !ScenePackPanel.open) toast(s.msg); working = false }
            State.None -> working = false
        }
    }
    if (!ScenePackPanel.open || state == State.Ready) return

    fun close() { ScenePackPanel.open = false; ScenePack.dismissError() }
    fun choose() { runCatching { pick.launch(arrayOf("*/*")) }.onFailure { toast(tr("手机里没有能选文件的应用")) } }
    val s = state
    MdDialog(
        onDismissRequest = { close() },
        title = { Text(tr("立体场景")) },
        text = {
            Column {
                when (s) {
                    is State.Downloading -> {
                        MdProgressBar(s.progress); Gap(8.dp)
                        Text(tr("已下载 {0} / {1} MB", "%.1f".format(s.progress * ScenePack.spec.size / 1e6), ScenePack.sizeMb), fontSize = 13.sp, color = P.ink)
                        if (s.mirror) Text(tr("GitHub 连不上，正在用加速线路下载"), fontSize = 12.sp, color = P.sub)
                        Text(tr("可以先去做别的，下好会自动换上。"), fontSize = 12.sp, color = P.sub)
                    }
                    State.Installing -> { MdProgressBar(-1f); Gap(8.dp); Text(tr("正在核对并装好，大约几秒钟"), fontSize = 13.sp, color = P.ink) }
                    else -> {
                        Text(tr("立体场景要单独下载，大约 {0} MB；场景有更新时，以前下过的也要重新下一次。下好以后首页自动换上，没下载之前先用像素场景，宠物、萌点和记录都不受影响。", ScenePack.sizeMb))
                        if (s is State.Failed) { Gap(8.dp); Text(s.msg, fontSize = 13.sp, color = P.danger) }
                        else if (!ScenePack.bundled && remember(s) { ScenePack.metered(ctx) }) { Gap(8.dp); Text(tr("现在没连 Wi-Fi，下载会用掉大约 {0} MB 流量。", ScenePack.sizeMb), fontSize = 13.sp, color = P.danger) }
                        Gap(6.dp)
                        if ((s as? State.Failed)?.why == Why.WRONG_FILE) TextButton({ ScenePack.download() }) { Text(tr("改成下载")) }
                        else TextButton({ choose() }) { Text(tr("从手机里选资源包")) }
                    }
                }
            }
        },
        confirmButton = when {
            s is State.Downloading -> ({ TextButton({ close() }) { Text(tr("放到后台")) } })
            // 还没公开：再点也下不来，只留「从手机里选」
            s == State.Installing || (s as? State.Failed)?.why == Why.NOT_PUBLISHED -> null
            // 选错了文件、文件打不开：要重来的是「选文件」，不是去下载
            (s as? State.Failed)?.why == Why.WRONG_FILE -> ({ TextButton({ choose() }) { Text(tr("重新选文件")) } })
            else -> ({ TextButton({ ScenePack.download() }) { Text(if (s is State.Failed) tr("再试一次") else tr("现在下载")) } })
        },
        dismissButton = when (s) {
            is State.Downloading -> ({ TextButton({ ScenePack.cancelDownload() }) { Text(tr("停止下载")) } })
            State.Installing -> null
            is State.Failed -> ({ TextButton({ close() }) { Text(tr("关闭")) } })
            else -> ({ TextButton({ close() }) { Text(tr("以后再说")) } })
        },
    )
}

/** 我的 → 界面主题：立体场景资源装没装、多大，装了能一键删掉 */
@Composable
fun ScenePackRow() {
    val state by ScenePack.state.collectAsState()
    val toast = toaster()
    var sure by remember { mutableStateOf(false) }
    val s = state
    Row(Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) {
            Text(tr("立体场景资源"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(when (s) {
                State.Ready -> tr("已装好，占 {0} MB", ScenePack.sizeMb)
                is State.Downloading -> tr("正在下载 {0}%", (s.progress * 100).toInt())
                State.Installing -> tr("正在核对并装好，大约几秒钟")
                else -> tr("还没下载，大约 {0} MB", ScenePack.sizeMb)
            }, fontSize = 12.sp, color = P.sub)
        }
        if (s == State.Ready) TextButton({ sure = true }) { Text(tr("删除"), color = P.danger) }
        else TextButton({ ScenePackPanel.open = true }) { Text(if (s is State.Downloading || s == State.Installing) tr("查看") else tr("下载")) }
    }
    if (sure) MdDialog(
        onDismissRequest = { sure = false },
        title = { Text(tr("删除立体场景资源？")) },
        text = { Text(tr("能腾出大约 {0} MB，首页换回像素场景。宠物、萌点和记录不受影响，以后可以再下载。", ScenePack.sizeMb)) },
        confirmButton = { TextButton({ sure = false; ScenePack.delete(); toast(tr("已删除，首页换回像素场景")) }) { Text(tr("删除"), color = P.danger) } },
        dismissButton = { TextButton({ sure = false }) { Text(tr("取消")) } },
    )
}
