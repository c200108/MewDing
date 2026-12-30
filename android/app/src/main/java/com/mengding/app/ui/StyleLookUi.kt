package com.mengding.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.tr

/** 我的 → 界面风格：正在用的（或正在试用的）风格的配色和欢迎页，各风格分开记，跟着风格送，不另收萌点 */
@Composable
fun StyleLookPicker() {
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val trial by StyleTrial.run.collectAsState()
    val style = StyleTrial.effective(cfg, trial)
    fun set(f: (com.mengding.app.data.Settings) -> com.mengding.app.data.Settings) = Store.update { it.copy(settings = f(it.settings)) }

    SectionTitle(tr("配色"))
    val now = StyleLook.color(cfg.settings, style)
    // 字放大或屏幕窄时一行排三个，名字不会挤没
    val perRow = if (LocalConfiguration.current.screenWidthDp / LocalDensity.current.fontScale < 330) 3 else 6
    Column(Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).mdTile(false, radius = 20.dp).padding(horizontal = 6.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Themes.all.chunked(perRow).forEach { row ->
            Row(Modifier.fillMaxWidth()) {
                row.forEach { t ->
                    val sel = t.key == now.key
                    Column(Modifier.weight(1f).selectable(sel, role = Role.RadioButton) { if (!sel) { set { StyleLook.setColor(it, style, t.key) }; toast(tr("已换成「{0}」", t.name)) } }.padding(vertical = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        Swatch(t, sel)
                        Text(t.name, Modifier.padding(top = 5.dp), fontSize = 12.sp, maxLines = 1, softWrap = false, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center,
                            fontWeight = if (sel) FontWeight.Bold else FontWeight.Normal, color = if (sel) P.ink else P.sub)
                    }
                }
            }
        }
    }

    SectionTitle(tr("欢迎页"))
    val welcome = StyleLook.welcome(cfg.settings, style)
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val list = Welcomes.of(style)
        list.forEach { w ->
            val sel = w.key == welcome.key
            Column(Modifier.weight(1f).selectable(sel, role = Role.RadioButton) { if (!sel) { set { StyleLook.setWelcome(it, style, w.key) }; toast(tr("已换成「{0}」", w.name)) } },
                horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).mdTile(sel, radius = 16.dp).padding(5.dp)) { WelcomeThumb(w) }
                Text(w.name, Modifier.padding(top = 4.dp), fontSize = 13.sp, fontWeight = FontWeight.Bold, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(if (sel) tr("使用中") else "", fontSize = 11.sp, color = P.mintDeep, maxLines = 1)
            }
        }
        repeat(3 - list.size) { Spacer(Modifier.weight(1f)) }
    }
    Gap(12.dp)
}

/** 色块：框和选中的样子跟着当前风格的卡片（像素是黄框），选中的打勾 */
@Composable
private fun Swatch(t: UiTheme, sel: Boolean) {
    val k = Md.kind
    Box(Modifier.size(44.dp).mdTile(sel, t.primary, radius = 12.dp).padding(6.dp), contentAlignment = Alignment.Center) {
        val shape = when (k) { MdKind.CREAM -> CircleShape; MdKind.COMIC -> RoundedCornerShape(7.dp); else -> RoundedCornerShape(5.dp) }
        Box(Modifier.fillMaxSize().then(when (k) {
            MdKind.PIXEL -> Modifier.pxPlate(t.primary)
            MdKind.COMIC -> Modifier.clip(shape).background(t.primary).border(2.dp, mdOutline(), shape)
            else -> Modifier.clip(shape).background(t.primary)
        }))
        if (sel) Canvas(Modifier.size(18.dp)) {
            val u = size.width / 9
            if (k == MdKind.PIXEL) CHECK.forEach { (x, y) -> drawRect(Color.White, Offset(x * u, y * u), Size(u + .5f, 2 * u)) }
            else drawPath(Path().apply { moveTo(1.4f * u, 4.8f * u); lineTo(3.7f * u, 7f * u); lineTo(7.8f * u, 2.2f * u) }, Color.White, style = Stroke(1.5f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
        }
    }
}

/** 像素对勾：每一列一小竖条 */
private val CHECK = listOf(1 to 4, 2 to 5, 3 to 6, 4 to 5, 5 to 4, 6 to 3, 7 to 2)

@Composable
private fun WelcomeThumb(w: Welcome) {
    val frame = Modifier.fillMaxWidth().aspectRatio(1080f / 1960f)
    val scene = rememberRaw(w.scene, 2)
    val sign = rememberRaw(w.sign.id, 2)
    Canvas(frame.clipToBounds().background(w.base)) {
        val fit = WelcomeSpec.cover(size.width, size.height)
        scene?.let { drawWelcomeImage(it, fit, FULL) }
        sign?.let { drawWelcomeImage(it, fit, w.sign.box) }
    }
}
