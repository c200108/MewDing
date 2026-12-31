package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.selection.toggleable
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import android.widget.Toast
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.Time
import com.mengding.app.pet.Sprites
import com.mengding.app.pet.Foods
import com.mengding.app.pet.PetFx
import kotlinx.coroutines.delay
import java.time.LocalTime

val P @Composable get() = LocalPalette.current

/** 会动的像素宠物。按整数倍放大、不做平滑，保持像素清晰 */
@Composable
fun PetSprite(species: String, action: String, size: Dp, modifier: Modifier = Modifier, outfits: List<String> = emptyList()) {
    val ctx = LocalContext.current
    val sheet = remember(species) { Sprites.sheet(ctx, species).asImageBitmap() }
    val wear = remember(species, outfits) {
        com.mengding.app.pet.Outfits.ordered(ctx, outfits).mapNotNull { Sprites.wearSheet(ctx, species, it)?.asImageBitmap() }
    }
    var frame by remember { mutableIntStateOf(0) }
    val transient by PetFx.transient.collectAsState()
    var clock by remember { mutableLongStateOf(Time.now()) }
    val a = Sprites.action(action)
    LaunchedEffect(action) {
        frame = 0
        while (true) {
            delay(a.delay.toLong())
            frame = (frame + 1) % Sprites.frames
        }
    }
    LaunchedEffect(transient) {
        while (transient != null) {
            clock = Time.now()
            delay(80)
        }
    }
    // 吃饭 / 喝水：捧着实际喂的东西一口口吃掉；不是喂食触发的（比如动作预览）就捧默认的饭团 / 清水循环吃
    val feeding = transient?.takeIf { it.action == action && Sprites.holds(action) && it.until > clock }
    val heldFood = feeding?.foodKey
    val heldStage = feeding?.biteStage(clock) ?: Sprites.loopStage(frame)
    Canvas(modifier.size(size)) {
        val s = Sprites.size
        drawImage(
            sheet,
            srcOffset = IntOffset(frame * s, a.row * s), srcSize = IntSize(s, s),
            dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
            filterQuality = FilterQuality.None,
        )
        wear.forEach { w ->
            drawImage(
                w,
                srcOffset = IntOffset(frame * s, a.row * s), srcSize = IntSize(s, s),
                dstSize = IntSize(this.size.width.toInt(), this.size.height.toInt()),
                filterQuality = FilterQuality.None,
            )
        }
        if (Sprites.holds(action)) drawIntoCanvas { c ->
            Sprites.drawHeld(ctx, c.nativeCanvas, species, action, frame, heldFood, heldStage,
                android.graphics.RectF(0f, 0f, this.size.width.toInt().toFloat(), this.size.height.toInt().toFloat()))
        }
    }
}

@Composable
fun MCard(modifier: Modifier = Modifier, padding: Dp = 16.dp, content: @Composable ColumnScope.() -> Unit) {
    Column(
        modifier
            .fillMaxWidth()
            .mdPanel()
            .padding(padding),
        content = content,
    )
}

@Composable
fun SectionTitle(text: String, modifier: Modifier = Modifier) = MdSectionTitle(text, modifier)

@Composable
fun StatBar(label: String, value: Float, color: Color, modifier: Modifier = Modifier) {
    Column(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, color = P.sub)
            Spacer(Modifier.weight(1f))
            Text("${value.toInt()}", fontSize = 12.sp, color = P.ink, fontWeight = FontWeight.SemiBold)
        }
        Spacer(Modifier.height(4.dp))
        MdMeter(value, color)
    }
}

@Composable
fun PrimaryButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null,
                  pixelIcon: String? = null, onClick: () -> Unit) {
    MdButton(onClick, modifier.height(48.dp), enabled, MdRole.SOLID) {
        icon?.let {
            if (it === Ic.Plus && Md.kind == MdKind.PIXEL) PxIcon(PxArts.Plus, null, tint = Color.White) else Icon(it, null, Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
        }
        pixelIcon?.let { PixelImg(it, 20.dp); Spacer(Modifier.width(6.dp)) }
        Text(text, fontWeight = FontWeight.SemiBold)
    }
}

/** 一行放不下就整行等比缩小，不切字：小屏大字号下价格 16 会被切成 1 */
private fun Modifier.shrinkToFit() = layout { m, c ->
    val p = m.measure(c.copy(minWidth = 0, maxWidth = androidx.compose.ui.unit.Constraints.Infinity))
    val k = if (c.hasBoundedWidth && p.width > c.maxWidth) c.maxWidth.toFloat() / p.width else 1f
    layout((p.width * k).toInt(), p.height) {
        p.placeWithLayer(0, 0) { scaleX = k; scaleY = k; transformOrigin = androidx.compose.ui.graphics.TransformOrigin(0f, .5f) }
    }
}

/** 商店价格按钮：前面可加一小段字（例如"5个 八折"），后面是萌点图标和价格；永远一行显示 */
@Composable
fun PriceButton(price: Int, modifier: Modifier = Modifier, label: String? = null, primary: Boolean = true, onClick: () -> Unit) {
    // 漫画风的次要按钮一直是黄底，深色模式也用深色字
    val fg = if (primary) onMdSolid() else if (Md.kind == MdKind.COMIC) MdInk else P.ink
    val content: @Composable () -> Unit = {
        Row(Modifier.shrinkToFit(), verticalAlignment = Alignment.CenterVertically) {
            label?.let {
                Text(it, color = fg, fontSize = 13.sp, maxLines = 1, softWrap = false)
                Spacer(Modifier.width(4.dp))
            }
            PointsIcon(18.dp)
            Spacer(Modifier.width(3.dp))
            Text("$price", fontWeight = FontWeight.SemiBold, color = fg,
                fontSize = 15.sp, maxLines = 1, softWrap = false)
        }
    }
    if (primary) MdButton(onClick, modifier.height(44.dp), true, MdRole.SOLID, PaddingValues(horizontal = 8.dp)) { content() }
    else MdButton(onClick, modifier.height(40.dp), true, MdRole.PRIMARY, PaddingValues(horizontal = 8.dp)) { content() }
}

@Composable
fun GhostButton(text: String, modifier: Modifier = Modifier, enabled: Boolean = true, icon: ImageVector? = null, onClick: () -> Unit) {
    MdButton(onClick, modifier.height(44.dp), enabled, MdRole.PRIMARY, PaddingValues(horizontal = 14.dp)) {
        icon?.let {
            // 「我去睡了」这种有现成彩色小图标的，和卡片上的画法保持一致
            if (it === Ic.Moon && Md.kind != MdKind.PIXEL) StyleIconView(StyleIcons.Sleep, null, 22.dp, sticker = false)
            else MdIcon(it, null, Modifier.size(18.dp), tint = if (Md.kind == MdKind.COMIC) MdInk else P.mint)
            Spacer(Modifier.width(6.dp))
        }
        Text(text, color = if (Md.kind == MdKind.COMIC) MdInk else P.ink, fontWeight = FontWeight.Normal)
    }
}

@Composable
fun Pill(text: String, selected: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val k = Md.kind
    val shape = when (k) { MdKind.PIXEL -> PxNotch; MdKind.COMIC -> WobbleShape(11.dp, 1.dp); MdKind.LINE -> RoundedCornerShape(8.dp); else -> RoundedCornerShape(18.dp) }
    val ink = mdOutline()
    val dark = isSystemInDarkTheme()
    val on = if (dark && k != MdKind.PIXEL) LocalUiTheme.current.primaryDeep else if (dark) P.mint else LocalUiTheme.current.solid   // 主色太亮的换深一档，不然白字看不清
    Box(
        modifier
            .then(if (selected && k == MdKind.COMIC) Modifier.hardShadow(shape, ink, 2.dp, 2.dp) else if (selected && k == MdKind.PIXEL) Modifier.pxShadow(1, 0.3f) else Modifier)
            .clip(shape)
            .then(if (k == MdKind.PIXEL) Modifier.pxPlate(if (selected) P.mint else P.mintSoft, if (selected) PxLine else PxLineSoft,
                lo = if (selected) lerp(P.mint, Color.Black, 0.25f) else lerp(P.mintSoft, P.mint, 0.4f))
            else if (k == MdKind.CREAM) Modifier.creamPuff(shape, if (selected) CreamTone(on, lerp(on, Color.Black, .2f), Color.Transparent) else if (dark) CreamTone(P.line, lerp(P.line, Color.Black, .3f), Color.Transparent) else CreamTone(Color(0xFFFAF1E3), Color(0xFFE8D2B2), Color.Transparent), lip = 2.5.dp, elevation = 0.dp)
                .then(if (selected) Modifier.drawBehind { candyShine(size.height / 2, alpha = if (dark) .3f else .6f) } else Modifier)
            else if (k == MdKind.LINE) Modifier.offPrint(shape, if (selected) on else Color.Transparent, if (selected) penInk() else penInk().copy(alpha = .5f), if (selected) 2.dp else 0.dp)
            else Modifier.background(if (selected) on else if (dark) P.mintSoft else Color.White))
            .then(when (k) {
                MdKind.COMIC -> Modifier.border(2.dp, ink, shape)
                else -> Modifier
            })
            .clickable(onClick = onClick)
            .padding(horizontal = 14.dp, vertical = 8.dp),
    ) { Text(text, color = if (selected) onMdSolid() else P.ink, fontSize = 14.sp, maxLines = 1, softWrap = false) }
}

@Composable
fun ToggleRow(title: String, desc: String? = null, checked: Boolean, enabled: Boolean = true, onChange: (Boolean) -> Unit) {
    Row(
        // 整行就是一个开关：读屏连标题带说明一起念，并说出现在是开是关；里面那个小开关不再单独念一遍
        Modifier.fillMaxWidth().toggleable(checked, enabled = enabled, role = androidx.compose.ui.semantics.Role.Switch, onValueChange = onChange).padding(vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = if (enabled) P.ink else P.sub)
            desc?.let { Text(it, fontSize = 12.sp, color = P.sub) }
        }
        Spacer(Modifier.width(12.dp))
        Box(Modifier.clearAndSetSemantics {}) { MdSwitch(checked, onChange, enabled) }
    }
}

@Composable
fun NavRow(icon: ImageVector, title: String, desc: String? = null, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        MdRowIcon(icon)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(title, fontSize = 15.sp, color = P.ink)
            desc?.let { Text(it, fontSize = 12.sp, color = P.sub) }
        }
        MdIcon(Ic.Next, null, Modifier.size(18.dp), P.sub)
    }
}

@Composable
fun ValueRow(title: String, value: String, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(title, Modifier.weight(1f), fontSize = 15.sp, color = P.ink)
        Text(value, fontSize = 15.sp, color = P.mintDeep, fontWeight = FontWeight.Medium)
        Spacer(Modifier.width(4.dp))
        Icon(Ic.Next, null, Modifier.size(16.dp), tint = P.sub)
    }
}

/** 点一下弹出时间选择的一行 */
@Composable
fun TimeRow(title: String, value: String, onChange: (String) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueRow(title, value) { open = true }
    if (open) TimeDialog(value, title, { open = false }) { open = false; onChange(it) }
}

/** 数字步进 */
@Composable
fun StepperRow(title: String, value: Int, step: Int, min: Int, max: Int, unit: String, onChange: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 15.sp, color = P.ink)
        RoundIcon(Ic.Minus, desc = tr("{0}减少", title)) { onChange((value - step).coerceAtLeast(min)) }
        Text("$value$unit", Modifier.width(86.dp), fontSize = 15.sp, color = P.mintDeep,
            fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        RoundIcon(Ic.Plus, desc = tr("{0}增加", title)) { onChange((value + step).coerceAtMost(max)) }
    }
}

/** desc：给读屏软件念的，说清楚点了会怎样 */
@Composable
fun RoundIcon(icon: ImageVector, size: Dp = 32.dp, desc: String? = null, onClick: () -> Unit) {
    val k = Md.kind
    val shape = when (k) { MdKind.PIXEL -> androidx.compose.foundation.shape.CutCornerShape(3.dp); MdKind.COMIC -> WobbleShape(size * 0.3f, .9.dp); else -> RoundedCornerShape(size / 2) }
    val dark = isSystemInDarkTheme()
    val press = rememberMdPress()
    Box(
        Modifier.mdPressScale(press).size(size).clip(shape)
            .background(when (k) { MdKind.PIXEL -> MdParchment; MdKind.COMIC -> MdYellow; else -> Color.Transparent })
            .then(when (k) {
                MdKind.CREAM -> Modifier.creamPuff(shape, CreamTone(P.mintSoft, lerp(P.mintSoft, P.mint, if (dark) .25f else .42f), Color.Transparent), lip = size * .08f, elevation = 0.dp)
                MdKind.PIXEL -> Modifier.border(2.dp, MdWoodDark, shape)
                MdKind.COMIC -> Modifier.border(2.dp, mdOutline(), shape)
                MdKind.LINE -> Modifier.border(1.1.dp, penInk().copy(alpha = .75f), shape)
            })
            .mdPressRipple(press, shape)
            .mdClick(press, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) { MdIcon(icon, desc, Modifier.size(size * 0.55f), if (k == MdKind.PIXEL) MdWoodDark else if (k == MdKind.COMIC) MdInk else if (k == MdKind.LINE) penInk() else P.mintDeep) }
}

@Composable
fun Divider() = MdDivider()

@Composable
fun toaster(): (String) -> Unit {
    return { MdToasts.show(it) }
}

val SAVE_FAILED = tr("手机存储满了，刚才的记录还没存上。请清出空间，再回到萌叮")

/** 喝水、吃饭、睡觉打卡后的提示，带「撤销」；没存进手机就照实说 */
fun toastRecord(msg: String) {
    val undo = com.mengding.app.logic.Actions.takeUndo()
    // 已经知道存不进去时，等这次的结果出来再说；平时不等，存失败了由 AppRoot 把这条提示换掉
    if (com.mengding.app.data.Store.saveFailed.value) com.mengding.app.data.Store.flush()
    MdToasts.showUndo(if (undo != null && com.mengding.app.data.Store.saveFailed.value) SAVE_FAILED else msg, undo)
}

@Composable
fun Gap(h: Dp = 12.dp) = Spacer(Modifier.height(h))

@Composable
fun HRow(modifier: Modifier = Modifier, gap: Dp = 8.dp, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) =
    Row(modifier, horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically, content = content)
