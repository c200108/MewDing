package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asAndroidBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.vector.rememberVectorPainter
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.R
import kotlinx.coroutines.delay

/**
 * 第二批风格化部件（照 美术/UI重构/<风格>/X_图3 容器表、X_图4 便签表）：
 * 图标、底部导航、顶栏、分组标题、分割线、列表行图标、便签卡片、便签内的块、页签、徽标、状态条、底部弹层。
 * 颜色常量和 mdPanel 等基础件在 Md.kt。
 */

internal val MdWoodDark = Color(0xFF5B3A26)
internal val MdWoodLight = Color(0xFFC08A5B)
internal val MdParchment = Color(0xFFF3E2C3)
internal val MdNight = Color(0xFF2E3A5C)
internal val MdGold = Color(0xFFF4C24B)
internal val MdInk = Color(0xFF3B2A2A)
internal val MdYellow = Color(0xFFFFE27A)

// ---------------- 图标 ----------------

/** 风格化图标：像素风先把线条图标画进 18×18 小图、去掉半透明边，再按最近邻放大成硬边像素图标 */
@Composable
fun MdIcon(icon: ImageVector, desc: String?, modifier: Modifier = Modifier, tint: Color = LocalContentColor.current) {
    if (Md.kind != MdKind.PIXEL) { Icon(icon, desc, modifier, tint = tint); return }
    val painter = rememberVectorPainter(icon)
    val dir = LocalLayoutDirection.current
    val bmp = remember(icon, tint) {
        val n = 18
        val img = ImageBitmap(n, n)
        CanvasDrawScope().draw(Density(1f), dir, Canvas(img), Size(n.toFloat(), n.toFloat())) {
            with(painter) { draw(Size(n.toFloat(), n.toFloat()), colorFilter = ColorFilter.tint(tint)) }
        }
        val src = img.asAndroidBitmap()
        val px = IntArray(n * n)
        src.getPixels(px, 0, n, 0, 0, n, n)
        for (i in px.indices) px[i] = if ((px[i] ushr 24) >= 90) px[i] or (0xFF shl 24) else 0
        android.graphics.Bitmap.createBitmap(px, n, n, android.graphics.Bitmap.Config.ARGB_8888).asImageBitmap()
    }
    Image(bmp, desc, modifier, filterQuality = FilterQuality.None)
}

// ---------------- 条形底板（底部导航、编辑工具栏） ----------------

/** 贴在屏幕上下边的条：top = true 表示贴底（上边有边线） */
@Composable
fun Modifier.mdBar(top: Boolean = true): Modifier {
    val p = P
    val dark = isSystemInDarkTheme()
    fun Modifier.edge(c: Color, w: Dp, dash: Boolean = false) = drawBehind {
        val y = if (top) 0f else size.height
        drawLine(c, Offset(0f, y), Offset(size.width, y), w.toPx(),
            pathEffect = if (dash) PathEffect.dashPathEffect(floatArrayOf(8.dp.toPx(), 5.dp.toPx())) else null)
    }
    return when (Md.kind) {
        MdKind.CREAM -> this.drawBehind { drawCreamBar(dark, p.card, top) }
        MdKind.COMIC -> this.background(mdSurface()).halftone(if (dark) p.mint.copy(alpha = .16f) else Color(0xFFF6DFB2), 110.dp).edge(mdOutline(), 2.5.dp)
        MdKind.LINE -> this.background(mdSurface()).edge(penInk().copy(alpha = 0.55f), 1.dp)
        MdKind.PIXEL -> this.drawBehind { drawPxPlanks(top) }
    }
}

/** 底部导航整条（内容自己 weight 分格） */
@Composable
fun MdNavBar(content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier.fillMaxWidth().then(if (Md.kind == MdKind.PIXEL) Modifier.drawBehind { drawPxBar() } else Modifier.mdBar(top = true))
            .navigationBarsPadding().height(66.dp),
        horizontalArrangement = Arrangement.SpaceAround, verticalAlignment = Alignment.CenterVertically, content = content,
    )
}

/**
 * 底部导航一格。四种风格的图标都是整套自己画的：像素是木板上的彩色小物（px），选中套金框并抬高，见 PxNavItem；
 * 奶油、漫画、线条见 StyleNavItem。
 */
@Composable
internal fun RowScope.MdNavItem(selected: Boolean, label: String, px: PxArt, icon: StyleIcon, onClick: () -> Unit) {
    if (Md.kind == MdKind.PIXEL) PxNavItem(selected, label, px, onClick) else StyleNavItem(selected, label, icon, onClick)
}

// ---------------- 顶栏 ----------------

/** 返回键：奶油薄荷圆、漫画贴纸方块、线条只有细箭头、像素切角木框 */
@Composable
fun MdBackButton(onClick: () -> Unit) {
    val k = Md.kind
    val p = P
    val shape: Shape = when (k) { MdKind.COMIC -> RoundedCornerShape(10.dp); MdKind.PIXEL -> CutCornerShape(3.dp); else -> CircleShape }
    val press = rememberMdPress()
    Box(Modifier.size(44.dp), contentAlignment = Alignment.Center) {
        Box(
            Modifier.mdPressScale(press).size(if (k == MdKind.LINE) 44.dp else 38.dp)
                .then(if (k == MdKind.COMIC) Modifier.hardShadow(shape, mdOutline(), 2.dp, 2.dp) else Modifier)
                .clip(shape)
                .background(when (k) { MdKind.CREAM -> Color.Transparent; MdKind.COMIC -> mdSurface(); MdKind.PIXEL -> MdParchment; else -> Color.Transparent })
                .then(when (k) {
                    MdKind.CREAM -> Modifier.creamPuff(shape, creamTone(), lip = 3.dp, elevation = 0.dp)
                    MdKind.COMIC -> Modifier.border(2.dp, mdOutline(), shape)
                    MdKind.PIXEL -> Modifier.border(2.dp, MdWoodDark, shape)
                    else -> Modifier
                })
                .mdPressRipple(press, shape)
                .mdClick(press, onClick = onClick),
            contentAlignment = Alignment.Center,
        ) { MdIcon(Ic.Back, tr("返回"), Modifier.size(if (k == MdKind.LINE) 22.dp else 20.dp), if (k == MdKind.PIXEL) MdWoodDark else p.ink) }
    }
}

/** 页面标题：漫画是斜贴的黄色贴纸，像素是木牌，线条细字下面一道细线，奶油圆润粗体 */
@Composable
fun MdPageTitle(title: String, modifier: Modifier = Modifier) {
    val k = Md.kind
    val p = P
    when (k) {
        MdKind.COMIC -> Box(
            modifier.padding(start = 4.dp).graphicsLayer { rotationZ = -2f }.hardShadow(RoundedCornerShape(8.dp), mdOutline(), 2.dp, 2.dp)
                .clip(RoundedCornerShape(8.dp)).background(MdYellow).border(2.dp, mdOutline(), RoundedCornerShape(8.dp))
                .padding(horizontal = 12.dp, vertical = 3.dp),
        ) { Text(title, fontSize = 19.sp, fontWeight = FontWeight.ExtraBold, color = MdInk) }
        MdKind.PIXEL -> Box(
            modifier.padding(start = 4.dp).hardShadow(CutCornerShape(3.dp), Color.Black.copy(alpha = 0.3f), 3.dp, 3.dp)
                .clip(CutCornerShape(3.dp)).background(MdWoodDark).border(2.dp, MdWoodLight, CutCornerShape(3.dp))
                .padding(horizontal = 14.dp, vertical = 4.dp),
        ) { Text(title, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = MdParchment, letterSpacing = 1.sp) }
        MdKind.LINE -> Text(title, modifier.padding(start = 4.dp), fontSize = 19.sp, fontWeight = FontWeight.Medium, color = p.ink)
        MdKind.CREAM -> Text(title, modifier.padding(start = 4.dp), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = p.ink)
    }
}

/** 顶栏：返回键 + 标题 + 右侧按钮；线条风下面一道细线 */
@Composable
fun MdTopBar(title: String, onBack: (() -> Unit)?, actions: @Composable RowScope.() -> Unit = {}) {
    val topEdge = penHair()
    Row(
        Modifier.fillMaxWidth().height(58.dp)
            .then(if (Md.kind == MdKind.LINE) Modifier.drawBehind {
                drawLine(topEdge, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1.dp.toPx())
            } else Modifier)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (onBack != null) MdBackButton(onBack) else Spacer(Modifier.width(8.dp))
        Spacer(Modifier.width(4.dp))
        MdPageTitle(title)
        Spacer(Modifier.weight(1f))
        actions()
    }
}

/** 顶栏右侧的小图标按钮 */
@Composable
fun MdTopIcon(icon: ImageVector, desc: String?, tint: Color, onClick: () -> Unit) {
    val shape = if (Md.kind == MdKind.PIXEL) CutCornerShape(3.dp) else CircleShape
    Box(Modifier.size(44.dp).clip(shape).mdPressable(shape, onClick = onClick),
        contentAlignment = Alignment.Center) { MdIcon(icon, desc, Modifier.size(22.dp), tint) }
}

// ---------------- 分组标题、分割线 ----------------

/** 分组标题：奶油带小爪印，漫画是小黄贴纸，线条一条薄荷竖线，像素 ▶ 光标 */
@Composable
fun MdSectionTitle(text: String, modifier: Modifier = Modifier) {
    val k = Md.kind
    val p = P
    Row(modifier.padding(start = 4.dp, top = 18.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        when (k) {
            MdKind.CREAM -> {
                Box(Modifier.size(15.dp).drawBehind { pawPrint(Offset(size.width / 2, size.height * .56f), 3.4.dp.toPx(), p.mint) })
                Spacer(Modifier.width(5.dp))
                Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.sub)
            }
            MdKind.COMIC -> Box(
                Modifier.graphicsLayer { rotationZ = -1.5f }.hardShadow(WobbleShape(7.dp, .9.dp), mdOutline(), 1.5.dp, 1.5.dp).clip(WobbleShape(7.dp, .9.dp)).background(MdYellow)
                    .border(1.6.dp, mdOutline(), WobbleShape(7.dp, .9.dp)).padding(horizontal = 8.dp, vertical = 1.dp),
            ) { Text(text, fontSize = 13.sp, fontWeight = FontWeight.ExtraBold, color = MdInk) }
            MdKind.LINE -> {
                Box(Modifier.width(3.dp).height(13.dp).clip(RoundedCornerShape(2.dp)).background(p.mint))
                Spacer(Modifier.width(7.dp))
                Text(text, fontSize = 13.sp, fontWeight = FontWeight.Medium, color = p.sub)
            }
            MdKind.PIXEL -> {
                Text("▶", fontSize = 11.sp, color = if (isSystemInDarkTheme()) MdGold else MdWoodDark)
                Spacer(Modifier.width(6.dp))
                Text(text, fontSize = 14.sp, fontWeight = FontWeight.Bold, color = p.sub, letterSpacing = 1.sp)
            }
        }
    }
}

/**
 * 分割线三种：variant 0 列表里用的细线（奶油一排糖珠 / 漫画粗虚线 / 线条发丝线 / 像素点线），
 * 1 波浪线（漫画是折线），2 一排小爪印
 */
@Composable
fun MdDivider(variant: Int = 0, modifier: Modifier = Modifier) {
    val k = Md.kind
    val p = P
    val c = when (k) { MdKind.COMIC -> mdOutline().copy(alpha = 0.55f); MdKind.PIXEL -> MdWoodLight; MdKind.LINE -> penHair(); else -> creamTone().lip }
    Box(modifier.fillMaxWidth().height(if (variant == 0) 6.dp else 14.dp).drawBehind {
        val y = size.height / 2
        when (variant) {
            1 -> {
                val path = Path(); val step = 10.dp.toPx(); val amp = 3.dp.toPx(); var x = 0f
                path.moveTo(0f, y)
                while (x < size.width) {
                    if (k == MdKind.COMIC || k == MdKind.PIXEL) { path.lineTo(x + step / 2, y - amp); path.lineTo(x + step, y + amp) }
                    else path.quadraticBezierTo(x + step / 2, y + (if ((x / step).toInt() % 2 == 0) -amp else amp) * 2, x + step, y)
                    x += step
                }
                drawPath(path, c, style = Stroke(if (k == MdKind.COMIC) 2.5.dp.toPx() else 1.5.dp.toPx()))
            }
            2 -> {
                val gap = 22.dp.toPx(); var x = gap / 2
                while (x < size.width) { pawPrint(Offset(x, y), 4.dp.toPx(), if (k == MdKind.CREAM) p.pink.copy(alpha = 0.6f) else c); x += gap }
            }
            else -> when (k) {
                MdKind.CREAM -> { val r = 1.dp.toPx(); var x = r; while (x < size.width) { drawCircle(c, r, Offset(x, y)); x += 6.dp.toPx() } }
                MdKind.COMIC -> drawLine(c, Offset(0f, y), Offset(size.width, y), 2.dp.toPx(),
                    pathEffect = PathEffect.dashPathEffect(floatArrayOf(10.dp.toPx(), 6.dp.toPx())))
                MdKind.LINE -> drawLine(c, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
                MdKind.PIXEL -> { val s = 2.dp.toPx(); var x = 0f; while (x < size.width) { drawRect(c, Offset(x, y - s / 2), Size(s, s)); x += s * 3 } }
            }
        }
    })
}

private fun androidx.compose.ui.graphics.drawscope.DrawScope.pawPrint(c: Offset, r: Float, color: Color) {
    drawCircle(color, r, Offset(c.x, c.y + r * 0.4f))
    listOf(-1.25f to -1.1f, -0.42f to -1.65f, 0.42f to -1.65f, 1.25f to -1.1f).forEach { (dx, dy) ->
        drawCircle(color, r * 0.42f, Offset(c.x + dx * r, c.y + dy * r))
    }
}

// ---------------- 列表行图标、便签卡片、便签里的块 ----------------

/** 列表行左边的图标底座 */
@Composable
fun MdRowIcon(icon: ImageVector, accent: Color = P.mintDeep, size: Dp = 36.dp) {
    val k = Md.kind
    val p = P
    val shape: Shape = when (k) { MdKind.CREAM -> RoundedCornerShape(size * 0.36f); MdKind.COMIC -> WobbleShape(size * 0.28f, 1.dp); MdKind.LINE -> CircleShape; MdKind.PIXEL -> CutCornerShape(size * 0.09f) }
    val dark = isSystemInDarkTheme()
    // 奶油、漫画：按图标名固定挑一种颜色，一列里不会全是一个色
    val pick = (icon.name.fold(7) { a, ch -> a * 31 + ch.code } and 0x7fffffff) % 4
    val creamFace = if (dark) p.mintSoft else listOf(Color(0xFFFFE9B8), p.mintSoft, Color(0xFFFFD9E0), Color(0xFFD9ECFC))[pick]
    val creamLipC = if (dark) lerp(p.mintSoft, Color.Black, .35f) else listOf(Color(0xFFF2C877), lerp(p.mintSoft, p.mint, .45f), Color(0xFFF5AFBE), Color(0xFFA6CFF0))[pick]
    val comicFace = listOf(Color(0xFFFFE27A), Color(0xFFA9DDFB), Color(0xFFBFE8A6), Color(0xFFFFB9B0))[pick]
    val tint = penTint(a = .7f)
    Box(
        Modifier.size(size)
            .then(if (k == MdKind.COMIC && size > 40.dp) Modifier.hardShadow(shape, mdOutline(), 3.dp, 3.dp) else Modifier)
            .then(if (k == MdKind.CREAM) Modifier.creamPuff(shape, CreamTone(creamFace, creamLipC, Color.Transparent), lip = size * .07f, elevation = 0.dp) else Modifier.clip(shape))
            .background(when (k) { MdKind.LINE, MdKind.CREAM -> Color.Transparent; MdKind.PIXEL -> MdParchment; MdKind.COMIC -> comicFace })
            .then(when (k) {
                MdKind.COMIC -> Modifier.border(2.dp, mdOutline(), shape)
                // 线条：没有圈，图标后面错开垫一团淡色
                MdKind.LINE -> Modifier.drawBehind { drawCircle(tint, this.size.minDimension * .31f, Offset(this.size.width * .58f, this.size.height * .6f)) }
                MdKind.PIXEL -> Modifier.border(2.dp, MdWoodDark, shape)
                else -> Modifier
            }),
        contentAlignment = Alignment.Center,
    ) { MdIcon(icon, null, Modifier.size(size * 0.55f), when {
        k == MdKind.PIXEL -> MdWoodDark
        k == MdKind.COMIC -> MdInk
        k == MdKind.LINE -> if (accent == p.mintDeep) penInk() else accent
        dark || accent != p.mintDeep -> accent
        else -> listOf(Color(0xFFB9791F), p.mintDeep, Color(0xFFD9587E), Color(0xFF3F7FB5))[pick]
    }) }
}

/** 便签卡片 4 色（按便签 id 固定一种），奶油和像素顶上别一个小铃铛 */
@Composable
fun MdNoteCard(seed: String, modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val i = (seed.hashCode() and 0x7fffffff) % 4
    val shape = when (k) { MdKind.CREAM -> RoundedCornerShape(24.dp); MdKind.COMIC -> WobbleShape(15.dp); MdKind.LINE -> RoundedCornerShape(12.dp); MdKind.PIXEL -> CutCornerShape(5.dp) }
    val fill = if (dark) p.card else when (k) {
        MdKind.CREAM -> listOf(Color(0xFFFFFDF8), Color(0xFFFFE9EC), Color(0xFFE6F5EE), Color(0xFFFFF1CF))[i]
        MdKind.COMIC -> listOf(Color(0xFFFFEFA8), Color(0xFFCDE9FC), Color(0xFFFFD0D0), Color(0xFFD5F2D5))[i]
        MdKind.LINE -> Color.White
        MdKind.PIXEL -> listOf(MdParchment, Color(0xFFF7D2DD), Color(0xFFCDEBDD), Color(0xFFF6E2A6))[i]
    }
    val edge = listOf(Color(0xFF71BCA8), Color(0xFFF4A7B9), Color(0xFFD9C3A0), Color(0xFF8FC4E8))[i]
    val pin = k == MdKind.CREAM || k == MdKind.PIXEL
    val ui = LocalUiTheme.current
    val bellPal = remember(ui.key, dark) { StylePal.of(MdKind.CREAM, ui, dark, false, false) }
    Column(
        modifier.fillMaxWidth().padding(top = if (pin) 6.dp else 0.dp)
            .graphicsLayer { if (k == MdKind.COMIC) rotationZ = if (i % 2 == 0) -0.6f else 0.6f }
            .drawWithContent {
                drawContent()
                if (pin) {
                    // 小铃铛别针（像素风画成方块）
                    val cx = size.width / 2
                    if (k == MdKind.PIXEL) {
                        val s = 3.dp.toPx()
                        drawRect(MdGold, Offset(cx - s * 1.5f, -s), Size(s * 3, s * 2.5f))
                        drawRect(MdWoodDark, Offset(cx - s * 0.5f, s * 1.2f), Size(s, s))
                        drawRect(Color(0xFFE5606F), Offset(cx - s * 2f, -s * 1.6f), Size(s * 4, s * 0.7f))
                    } else {
                        val s = 22.dp.toPx()
                        withTransform({ translate(cx - s / 2, -s * .27f) }) { drawVArt(StyleIcons.Bell.cream, bellPal, s) }
                    }
                }
            }
            .then(when (k) {
                MdKind.CREAM -> Modifier.creamPuff(shape, if (dark) creamTone() else CreamTone(fill, listOf(Color(0xFFEFD9BC), Color(0xFFF3BFC9), Color(0xFFB5DCCB), Color(0xFFEFCB83))[i], Color.Transparent), lip = 4.dp)
                MdKind.COMIC -> Modifier.hardShadow(shape, mdOutline(), 3.dp, 3.dp)
                MdKind.PIXEL -> Modifier.hardShadow(shape, Color.Black.copy(alpha = 0.3f), 3.dp, 3.dp)
                else -> Modifier
            })
            .clip(shape).then(if (k == MdKind.CREAM) Modifier else Modifier.background(fill))
            .then(when (k) {
                MdKind.CREAM -> Modifier
                MdKind.COMIC -> Modifier.halftone(if (dark) p.mint.copy(alpha = .16f) else lerp(fill, MdInk, .14f)).border(2.5.dp, mdOutline(), shape)
                MdKind.LINE -> Modifier.border(1.dp, penHair(), shape).drawBehind {
                    drawRect(edge, Offset.Zero, Size(size.width, 3.dp.toPx()))
                }
                MdKind.PIXEL -> Modifier.border(3.dp, MdWoodDark, shape)
            })
            .padding(start = 16.dp, end = 16.dp, top = if (pin) 18.dp else 16.dp, bottom = 16.dp),
        content = content,
    )
}

/** 便签里的语音 / 视频 / 文件 / 提醒等小块的底 */
@Composable
fun Modifier.mdBlock(accent: Color = P.mint): Modifier {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val shape = when (k) { MdKind.CREAM -> RoundedCornerShape(18.dp); MdKind.COMIC -> RoundedCornerShape(12.dp); MdKind.LINE -> RoundedCornerShape(10.dp); MdKind.PIXEL -> CutCornerShape(3.dp) }
    return when (k) {
        MdKind.CREAM -> this.creamPuff(shape, if (dark) CreamTone(p.mintSoft, lerp(p.mintSoft, Color.Black, .3f), Color.Transparent)
            else CreamTone(lerp(accent, Color.White, .84f), lerp(accent, Color.White, .58f), Color.Transparent), lip = 2.5.dp, elevation = 0.dp)
        MdKind.COMIC -> this.hardShadow(shape, mdOutline(), 2.dp, 2.dp).clip(shape).background(if (dark) p.card else lerp(accent, Color.White, .74f)).border(2.dp, mdOutline(), shape)
        MdKind.LINE -> this.clip(shape).background(mdSurface()).border(1.dp, accent.copy(alpha = 0.6f), shape)
        MdKind.PIXEL -> this.clip(shape).background(if (dark) MdNight else MdParchment).border(2.dp, MdWoodDark, shape)
    }
}

/**
 * 可选中的格子（商店商品、宠物卡、换装格、主题卡、引导页选项、游戏入口……）：
 * 没选中是普通卡片，选中时加粗描边 / 换底色；漫画、像素带硬投影。radius 只影响奶油和线条。
 */
@Composable
fun Modifier.mdTile(selected: Boolean = false, accent: Color = P.mint, radius: Dp = 18.dp): Modifier {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val shape: Shape = when (k) {
        MdKind.CREAM -> RoundedCornerShape(radius + 4.dp)
        MdKind.COMIC -> WobbleShape(radius * 0.7f, 1.dp)
        MdKind.LINE -> RoundedCornerShape(radius * 0.6f)
        MdKind.PIXEL -> CutCornerShape(4.dp)
    }
    return when (k) {
        MdKind.CREAM -> {
            // 选中：整块换成主题色的软糖，下沿更厚，不描边
            this.creamPuff(shape, if (!selected) creamTone() else CreamTone(if (accent == p.mint && !dark) p.mintSoft else lerp(accent, if (dark) p.card else Color.White, .76f), lerp(accent, if (dark) Color.Black else Color.White, .16f), Color.Transparent),
                lip = if (selected) 6.dp else 4.dp, elevation = if (selected) 5.dp else 2.dp)
                .then(if (selected) Modifier.drawBehind { candyShine((radius + 4.dp).toPx(), 4.5.dp.toPx(), 2.2.dp.toPx(), if (dark) .22f else .9f) } else Modifier)
        }
        MdKind.COMIC -> this.hardShadow(shape, mdOutline(), if (selected) 4.dp else 2.dp, if (selected) 4.dp else 2.dp).clip(shape)
            .background(if (!selected) mdSurface() else if (dark) lerp(p.card, accent, .3f) else if (accent == p.mint) MdYellow else lerp(accent, Color.White, .74f))
            .border(if (selected) 2.5.dp else 2.dp, mdOutline(), shape)
        // 选中：墨线框，右下露出一条错开的主题色
        MdKind.LINE -> if (selected) this.hardShadow(shape, penTint(accent, if (dark) .35f else .3f), 3.dp, 3.dp).clip(shape).background(mdSurface()).border(1.3.dp, penInk(), shape)
            else this.clip(shape).background(mdSurface()).border(1.dp, penHair(), shape)
        MdKind.PIXEL -> this.hardShadow(shape, Color.Black.copy(alpha = 0.28f), 3.dp, 3.dp).clip(shape)
            .background(if (dark) MdNight else if (selected) Color(0xFFF8EBC4) else MdParchment)
            .border(if (selected) 3.dp else 2.dp, if (selected) MdGold else MdWoodDark, shape)
    }
}

/** 小标签底（「限定」「已拥有」「去设置」这类小字条） */
@Composable
fun Modifier.mdTag(accent: Color = P.mint): Modifier {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val shape: Shape = when (k) { MdKind.PIXEL -> CutCornerShape(2.dp); MdKind.COMIC -> WobbleShape(10.dp, .9.dp); MdKind.LINE -> RoundedCornerShape(7.dp); else -> RoundedCornerShape(50) }
    return when (k) {
        MdKind.CREAM -> this.creamPuff(shape, if (dark) CreamTone(lerp(accent, p.card, .72f), lerp(accent, Color(0xFF182220), .7f), Color.Transparent)
            else CreamTone(lerp(accent, Color.White, .8f), lerp(accent, Color.White, .5f), Color.Transparent), lip = 2.dp, elevation = 0.dp)
        MdKind.COMIC -> this.hardShadow(shape, mdOutline(), 1.5.dp, 1.5.dp).clip(shape).background(if (dark) Color(0xFF574A33) else MdYellow).border(1.8.dp, mdOutline(), shape)
        MdKind.LINE -> this.clip(shape).background(mdSurface()).border(1.dp, penInk().copy(alpha = .5f), shape)
        MdKind.PIXEL -> this.clip(PxNotch).pxPaper(night = isSystemInDarkTheme())
    }
}

// ---------------- 页签、徽标、状态条、底部弹层 ----------------

/** 页签：奶油气泡槽里的胶囊、漫画斜贴纸、线条下划线、像素木头页签 */
@Composable
fun MdTabs(options: List<Pair<String, String>>, selected: String, modifier: Modifier = Modifier, onSelect: (String) -> Unit) {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    Row(
        modifier.fillMaxWidth()
            .then(if (k == MdKind.CREAM) Modifier.clip(RoundedCornerShape(50)).background(if (dark) p.line else Color(0xFFF5E8D6)).padding(4.dp) else Modifier)
            .then(if (k == MdKind.LINE) Modifier.drawBehind {
                drawLine(p.line, Offset(0f, size.height - 1f), Offset(size.width, size.height - 1f), 1f)
            } else Modifier),
        horizontalArrangement = Arrangement.spacedBy(if (k == MdKind.CREAM || k == MdKind.LINE) 0.dp else 8.dp),
    ) {
        options.forEachIndexed { idx, (key, name) ->
            val on = key == selected
            val shape: Shape = when (k) {
                MdKind.CREAM -> RoundedCornerShape(50)
                MdKind.COMIC -> RoundedCornerShape(10.dp)
                MdKind.LINE -> RoundedCornerShape(0.dp)
                MdKind.PIXEL -> CutCornerShape(topStart = 4.dp, topEnd = 4.dp)
            }
            Box(
                Modifier.weight(1f)
                    .graphicsLayer { if (k == MdKind.COMIC) rotationZ = if (on) -2f else (if (idx % 2 == 0) 1f else -1f) }
                    .then(if (k == MdKind.COMIC && on) Modifier.hardShadow(shape, mdOutline(), 2.dp, 2.dp) else Modifier)
                    .clip(shape)
                    .background(when (k) {
                        MdKind.CREAM -> Color.Transparent
                        MdKind.COMIC -> if (on) MdYellow else mdSurface()
                        MdKind.LINE -> Color.Transparent
                        MdKind.PIXEL -> if (on) MdParchment else MdWoodLight.copy(alpha = 0.55f)
                    })
                    .then(when (k) {
                        MdKind.CREAM -> if (on) Modifier.creamPuff(shape, CreamTone(p.mint, lerp(p.mint, Color.Black, .2f), Color.Transparent), lip = 3.dp, elevation = 0.dp)
                            .drawBehind { candyShine(size.height / 2) } else Modifier
                        MdKind.COMIC -> Modifier.border(2.dp, mdOutline(), shape)
                        MdKind.PIXEL -> Modifier.border(2.dp, MdWoodDark, shape)
                        MdKind.LINE -> if (on) Modifier.drawBehind {
                            drawLine(p.mint, Offset(size.width * 0.2f, size.height - 1.dp.toPx()), Offset(size.width * 0.8f, size.height - 1.dp.toPx()), 2.dp.toPx())
                        } else Modifier
                        else -> Modifier
                    })
                    .selectable(on, role = androidx.compose.ui.semantics.Role.Tab) { onSelect(key) }.padding(vertical = 9.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(name, fontWeight = if (on) FontWeight.Bold else FontWeight.Medium, fontSize = 14.sp,
                    color = when {
                        k == MdKind.CREAM && on -> if (dark) MdInk else Color.White
                        k == MdKind.COMIC -> if (on || !dark) MdInk else p.ink
                        k == MdKind.PIXEL -> MdWoodDark
                        on -> p.mintDeep
                        else -> p.sub
                    })
            }
        }
    }
}

/** 红点徽标（text 为空就是小红点） */
@Composable
fun MdBadge(text: String = "", modifier: Modifier = Modifier) {
    val k = Md.kind
    val shape: Shape = if (k == MdKind.PIXEL) CutCornerShape(2.dp) else RoundedCornerShape(50)
    Box(
        modifier.then(if (text.isEmpty()) Modifier.size(9.dp) else Modifier.height(18.dp))
            .clip(shape).background(Color(0xFFFF6B6B))
            .then(when (k) {
                MdKind.COMIC -> Modifier.border(1.5.dp, mdOutline(), shape)
                MdKind.PIXEL -> Modifier.border(1.5.dp, MdWoodDark, shape)
                else -> Modifier.border(1.5.dp, Color.White, shape)
            })
            .padding(horizontal = if (text.isEmpty()) 0.dp else 5.dp),
        contentAlignment = Alignment.Center,
    ) { if (text.isNotEmpty()) Text(text, color = Color.White, fontSize = 11.sp, fontWeight = FontWeight.Bold) }
}

/** 数值条（0..100）：奶油带光泽、漫画斜纹加描边、线条细条、像素分段血条 */
@Composable
fun MdMeter(value: Float, color: Color, modifier: Modifier = Modifier, warnBelow: Float = 30f) {
    val k = Md.kind
    val p = P
    val f = (value / 100f).coerceIn(0f, 1f)
    val c = if (value < warnBelow) p.danger else color
    val h = when (k) { MdKind.LINE -> 4.dp; MdKind.PIXEL -> 10.dp; MdKind.COMIC -> 11.dp; else -> 8.dp }
    val dark = isSystemInDarkTheme()
    val shape: Shape = if (k == MdKind.PIXEL) CutCornerShape(2.dp) else RoundedCornerShape(50)
    Box(
        modifier.fillMaxWidth().height(h).clip(shape)
            .background(when (k) { MdKind.PIXEL -> MdNight; MdKind.CREAM -> if (dark) p.line else Color(0xFFF3E6D4); else -> p.line })
            .then(when (k) {
                MdKind.COMIC -> Modifier.border(1.5.dp, mdOutline(), shape)
                MdKind.PIXEL -> Modifier.border(1.5.dp, MdWoodDark, shape)
                else -> Modifier
            })
            .drawBehind {
                when (k) {
                    MdKind.PIXEL -> {
                        val n = 10; val gap = 1.5.dp.toPx(); val inset = 2.dp.toPx()
                        val w = (size.width - inset * 2 - gap * (n - 1)) / n
                        for (s in 0 until n) if (s < (f * n + 0.001f).toInt().coerceAtLeast(if (f > 0f) 1 else 0))
                            drawRect(c, Offset(inset + s * (w + gap), inset), Size(w, size.height - inset * 2))
                    }
                    else -> {
                        val w = size.width * f
                        if (k == MdKind.CREAM) drawRoundRect(lerp(c, Color.Black, .16f), Offset.Zero, Size(w, size.height), CornerRadius(size.height / 2))
                        drawRoundRect(c, Offset.Zero, Size(w, if (k == MdKind.CREAM) size.height * .76f else size.height), CornerRadius(size.height / 2))
                        if (k == MdKind.COMIC) {
                            val step = 7.dp.toPx(); var x = -size.height
                            while (x < w) {
                                drawLine(Color.White.copy(alpha = 0.35f), Offset(x, size.height), Offset((x + size.height).coerceAtMost(w), 0f), 2.dp.toPx())
                                x += step
                            }
                        }
                        if (k == MdKind.CREAM && w > size.height)
                            drawRoundRect(Color.White.copy(alpha = 0.55f), Offset(size.height * 0.55f, size.height * 0.17f),
                                Size(((w - size.height) * .5f).coerceIn(0f, 12.dp.toPx()), size.height * 0.2f), CornerRadius(size.height))
                    }
                }
            },
    )
}

/** 底部弹层的底（我的小仓库等）：顶边圆角 / 切角 + 风格描边 + 抓手条 */
@Composable
fun Modifier.mdSheet(): Modifier {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val shape = when (k) {
        MdKind.CREAM -> RoundedCornerShape(topStart = 30.dp, topEnd = 30.dp)
        MdKind.COMIC -> RoundedCornerShape(topStart = 18.dp, topEnd = 18.dp)
        MdKind.LINE -> RoundedCornerShape(topStart = 14.dp, topEnd = 14.dp)
        MdKind.PIXEL -> CutCornerShape(topStart = 6.dp, topEnd = 6.dp)
    }
    val bg = when (k) { MdKind.PIXEL -> if (dark) MdNight else MdParchment; MdKind.LINE -> mdSurface(); MdKind.COMIC -> mdSurface(); else -> p.cream }
    return this.shadow(if (k == MdKind.LINE) 4.dp else 12.dp, shape).clip(shape)
        .background(if (k == MdKind.CREAM && !dark) Color(0xFFFFFDF9) else bg)
        .then(when (k) {
            MdKind.CREAM -> Modifier.border(3.dp, creamTone().lip, shape)
            MdKind.COMIC -> Modifier.border(3.dp, mdOutline(), shape)
            MdKind.LINE -> Modifier.border(1.1.dp, penInk().copy(alpha = 0.6f), shape)
            MdKind.PIXEL -> Modifier.border(3.dp, MdWoodDark, shape)
        })
}

@Composable
fun MdGrabber(modifier: Modifier = Modifier) {
    val k = Md.kind
    val p = P
    Box(modifier.padding(top = 8.dp).size(if (k == MdKind.PIXEL) 30.dp else 38.dp, if (k == MdKind.PIXEL) 6.dp else 5.dp)
        .clip(if (k == MdKind.PIXEL) CutCornerShape(1.dp) else RoundedCornerShape(3.dp))
        .background(when (k) { MdKind.PIXEL -> MdWoodLight; MdKind.COMIC -> mdOutline(); MdKind.CREAM -> creamTone().lip; else -> p.line }))
}

/** 像素风的「加载中」：4 帧奔跑小猫（D 控件表裁出） */
@Composable
fun MdPixelCatRunner(modifier: Modifier = Modifier) {
    var f by remember { mutableIntStateOf(0) }
    LaunchedEffect(Unit) { while (true) { delay(120); f = (f + 1) % 4 } }
    val ids = listOf(R.drawable.md_pixel_cat0, R.drawable.md_pixel_cat1, R.drawable.md_pixel_cat2, R.drawable.md_pixel_cat3)
    Image(ImageBitmap.imageResource(ids[f]), tr("加载中"), modifier, filterQuality = FilterQuality.None)
}
