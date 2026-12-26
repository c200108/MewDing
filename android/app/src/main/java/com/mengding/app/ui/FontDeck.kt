package com.mengding.app.ui

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.I18n
import com.mengding.app.logic.tr
import kotlinx.coroutines.launch

/** 叠卡怎么分：下好的（含系统默认）在上面一叠，没下的收进最下面一小摞；打开的那张只能有一张 */
object FontDeck {
    fun split(keys: List<String>, has: (String) -> Boolean) = keys.partition { it == "system" || has(it) }
    /** 点一张卡：没开就开它（别的自动收回），开着就收回 */
    fun toggle(open: String?, tapped: String): String? = if (open == tapped) null else tapped
}

/** 没下载的字体，名字用它自己的字形写（打包好的小图，白字透明底，按主题染色）；英文界面用普通文字 */
private val nameArt = mapOf(
    "kuaile" to R.drawable.fontname_kuaile, "muzai" to R.drawable.fontname_muzai, "smiley" to R.drawable.fontname_smiley,
    "wenkai" to R.drawable.fontname_wenkai, "glow" to R.drawable.fontname_glow, "xiaowei" to R.drawable.fontname_xiaowei,
    "huangyou" to R.drawable.fontname_huangyou, "chill" to R.drawable.fontname_chill, "yozai" to R.drawable.fontname_yozai,
    "xiaolai" to R.drawable.fontname_xiaolai, "ark" to R.drawable.fontname_ark,
)

/** 后一张往上叠住前一张的下沿 */
private fun Modifier.tuck(by: Dp) = layout { m, c ->
    val p = m.measure(c); val d = by.roundToPx()
    layout(p.width, (p.height - d).coerceAtLeast(0)) { p.place(0, -d) }
}

/** 「字体」部分：一叠可以抽出来看的字卡 */
@Composable
fun FontCards() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val scope = rememberCoroutineScope()
    val progress = remember { mutableStateMapOf<String, Float>() }
    var ver by remember { mutableIntStateOf(0) }   // 删除、下载后重新分堆
    val (mine, more) = remember(ver, cfg.settings.fontKey) {
        val (a, b) = FontDeck.split(AppFonts.all.map { it.key }) { AppFonts.has(ctx, it) }
        a.map(AppFonts::of) to b.map(AppFonts::of)
    }
    val using = cfg.settings.fontKey.takeIf { k -> mine.any { it.key == k } } ?: "system"
    var open by rememberSaveable { mutableStateOf<String?>(using) }
    var fan by rememberSaveable { mutableStateOf(false) }

    fun download(o: AppFonts.Option) {
        if (progress.containsKey(o.key)) return
        progress[o.key] = 0f
        scope.launch {
            val err = AppFonts.download(ctx, o) { v -> progress[o.key] = v }
            progress.remove(o.key)
            if (err == null) { AppFonts.use(ctx, o.key); ver++; open = o.key; toast(tr("「{0}」下载好了，已经换上", o.name)) }
            else toast(err + tr("，可以换个网络再试"))
        }
    }

    HeadRow(tr("我的字卡"), tr("{0} 款，点一张抽出来看", mine.size))
    mine.forEachIndexed { i, o ->
        FontCard(o, i, open == o.key, using == o.key, has = true, progress = null, onTap = { open = FontDeck.toggle(open, o.key) }) {
            Text(tr("萌叮 · 今天也要好好喝水呀 123"), Modifier.padding(vertical = 10.dp), fontSize = 18.sp, color = P.ink, fontFamily = previewFamily(o, ver))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(o.author, Modifier.weight(1f), fontSize = 11.sp, color = P.sub)
                if (o.key != "system") Text(tr("删除"), Modifier.clip(RoundedCornerShape(8.dp))
                    .clickable(role = Role.Button) { AppFonts.delete(ctx, o.key); ver++; open = null; toast(tr("已删除「{0}」", o.name)) }
                    .padding(horizontal = 12.dp, vertical = 12.dp), fontSize = 13.sp, color = P.danger)
                if (using != o.key) PrimaryButton(tr("使用")) { AppFonts.use(ctx, o.key); toast(tr("已换成「{0}」", o.name)) }
            }
        }
    }
    if (more.isEmpty()) return
    Gap(10.dp)
    HeadRow(tr("还没下载"), tr("选了才联网下载"))
    // 正在下载的不能藏在摞里
    if (!fan && progress.isEmpty()) FontPile(more) { fan = true }
    else {
        more.forEachIndexed { i, o ->
            FontCard(o, i, open == o.key || progress.containsKey(o.key), false, has = false, progress = progress[o.key], onTap = { open = FontDeck.toggle(open, o.key) }) {
                Gap(8.dp)
                val p = progress[o.key]
                if (p != null) { Text(tr("下载中 {0}%", (p * 100).toInt()), fontSize = 13.sp, color = P.mintDeep); Gap(6.dp); MdProgressBar(p) }
                else Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(tr("下载后自动换上"), Modifier.weight(1f), fontSize = 12.sp, color = P.sub)
                    PrimaryButton(tr("下载")) { download(o) }
                }
            }
        }
        if (progress.isEmpty()) Text(tr("收成一摞"), Modifier.fillMaxWidth().clickable(role = Role.Button) { fan = false; if (more.any { it.key == open }) open = null }.padding(14.dp),
            fontSize = 14.sp, color = P.mintDeep, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
    }
}

@Composable
private fun HeadRow(title: String, hint: String) {
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        Text(title, fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
        Text(hint, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = androidx.compose.ui.text.style.TextAlign.End)
    }
}

@Composable
private fun previewFamily(o: AppFonts.Option, ver: Int): FontFamily {
    val ctx = LocalContext.current
    return remember(o.key, ver) {
        if (o.key == "system" || !AppFonts.has(ctx, o.key)) null else runCatching { FontFamily(Font(AppFonts.file(ctx, o.key))) }.getOrNull()
    } ?: FontFamily.Default
}

/** 一张字卡：平时只露出一条（名字 + 这款字的样子），抽出来才有大样和按钮 */
@Composable
private fun FontCard(o: AppFonts.Option, i: Int, open: Boolean, using: Boolean, has: Boolean, progress: Float?, onTap: () -> Unit, body: @Composable () -> Unit) {
    val state = if (open) tr("已展开") else tr("已收起")
    Column(
        Modifier.then(if (i > 0) Modifier.tuck(10.dp) else Modifier).fillMaxWidth().padding(bottom = if (open) 14.dp else 3.dp, end = 3.dp)
            .mdTile(using, radius = 20.dp).padding(horizontal = 14.dp).padding(bottom = 12.dp),
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button, onClick = onTap).semantics(mergeDescendants = true) { stateDescription = state },
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            FontName(o, has, if (using) tagInk() else P.ink)
            when {
                has && !open && !using -> Text(tr("今天也要好好喝水呀"), Modifier.weight(1f).semantics { contentDescription = "" }, fontSize = 14.sp, color = P.sub, maxLines = 1,
                    overflow = TextOverflow.Clip, softWrap = false, textAlign = androidx.compose.ui.text.style.TextAlign.End, fontFamily = previewFamily(o, 0))
                else -> Spacer(Modifier.weight(1f))
            }
            if (using) Text(tr("正在使用"), fontSize = 12.sp, fontWeight = FontWeight.SemiBold, color = tagInk(), maxLines = 1)
            else if (!has && progress == null) Text("${o.sizeMb}MB", fontSize = 12.sp, color = P.sub, maxLines = 1)
        }
        AnimatedVisibility(open, enter = expandVertically() + fadeIn(), exit = shrinkVertically() + fadeOut()) {
            Column(Modifier.fillMaxWidth()) {
                Text(o.desc + if (has && o.sizeMb > 0) " · ${o.sizeMb}MB" else "", fontSize = 13.sp, color = P.sub)
                body()
            }
        }
    }
}

@Composable
private fun FontName(o: AppFonts.Option, has: Boolean, color: androidx.compose.ui.graphics.Color) {
    val art = if (has || I18n.table.isNotEmpty()) null else nameArt[o.key]
    if (art == null) Text(o.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = color, maxLines = 1, overflow = TextOverflow.Ellipsis)
    else Image(painterResource(art), o.name, Modifier.height(with(LocalDensity.current) { 25.sp.toDp() }), contentScale = ContentScale.FillHeight, colorFilter = ColorFilter.tint(color))
}

/** 没下载的收成一小摞，点一下摊开 */
@Composable
private fun FontPile(more: List<AppFonts.Option>, onOpen: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(end = 3.dp).clickable(role = Role.Button, onClick = onOpen).semantics(mergeDescendants = true) {}) {
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(horizontal = 24.dp).height(40.dp).mdTile(false, radius = 20.dp))
        Box(Modifier.align(Alignment.BottomCenter).fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 8.dp).height(40.dp).mdTile(false, radius = 20.dp))
        Row(Modifier.fillMaxWidth().padding(bottom = 16.dp).mdTile(false, radius = 20.dp).padding(14.dp),
            verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            Column(Modifier.weight(1f)) {
                Text(tr("还有 {0} 款字体", more.size), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                Text(more.take(4).joinToString(tr("、")) { it.name } + "…", fontSize = 12.sp, color = P.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Text(tr("摊开"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.mintDeep, maxLines = 1)
        }
    }
}
