package com.mengding.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathFillType
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawOutline
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 奶油气泡、漫画贴纸、清新线条的底板、相框、底栏（像素风的在 PixelArt.kt）。
 *   奶油 = 奶油 + 饼干：白奶油面，下沿一层饼干色厚边；相框是一圈花边饼干，底栏上沿是裱花
 *   漫画 = 贴纸：边线有一点手抖，墨线粗，角上有网点；相框是漫画分镜格
 *   线条 = 钢笔线稿：暖灰细线，主题色块错开一点；相框是用胶带贴在手账里的照片
 */

// ---------------- 颜色 ----------------

internal val CreamInk = Color(0xFF5B3F36)
private val Biscuit = Color(0xFFEFD9BC)          // 白奶油下面的饼干边
internal val BiscuitDeep = Color(0xFFE0AE6B)      // 输入框正在输入时的烤色边
private val BiscuitLine = Color(0xFFF6EADA)
private val Cookie = Color(0xFFE8B878)           // 饼干相框
private val CookieEdge = Color(0xFFCB9150)
private val CookieHole = Color(0xFFD39C5C)
private val CreamLipLine = Color(0xFFFFF4DF)
private val CreamShadow = Color(0xFF9A6A45)
private val PenInk = Color(0xFF4B4048)

/** 奶油面、饼干边、细边：深色模式换成可可色 */
internal class CreamTone(val face: Color, val lip: Color, val line: Color)
@Composable
internal fun creamTone(fill: Color? = null): CreamTone {
    val dark = isSystemInDarkTheme()
    val p = P
    if (fill != null && fill != p.card) return CreamTone(fill, lerp(fill, if (dark) Color.Black else CookieEdge, if (dark) .35f else .28f), Color.Transparent)
    return if (dark) CreamTone(p.card, Color(0xFF182220), Color(0xFF34433F)) else CreamTone(Color(0xFFFFFEFB), Biscuit, BiscuitLine)
}

/** 线条风的线：深色模式用浅灰 */
@Composable
internal fun penInk(): Color = if (isSystemInDarkTheme()) Color(0xFFD9D2D6) else PenInk
/** 线条风卡片的发丝线 */
@Composable
internal fun penHair(): Color = if (isSystemInDarkTheme()) Color(0xFF3D4A46) else Color(0xFFE6DED4)
/** 线条风错开的色块 */
@Composable
internal fun penTint(c: Color = P.mint, a: Float = .62f): Color = lerp(c, if (isSystemInDarkTheme()) P.card else Color.White, a)

// ---------------- 底板 ----------------

/** 奶油块：面 + 下沿厚边。lip = 厚边高度 */
internal fun Modifier.creamPuff(shape: Shape, tone: CreamTone, lip: Dp = 3.dp, elevation: Dp = 3.dp): Modifier =
    this.then(if (elevation > 0.dp) Modifier.shadow(elevation, shape, ambientColor = CreamShadow, spotColor = CreamShadow) else Modifier)
        .clip(shape).drawBehind {
            drawRect(tone.lip)
            val h = size.height - lip.toPx()
            if (h > 0f) drawOutline(shape.createOutline(Size(size.width, h), layoutDirection, this), tone.face)
            if (tone.line.alpha > 0f) drawOutline(shape.createOutline(size, layoutDirection, this), tone.line, style = Stroke(2.dp.toPx()))
        }

/** 糖果高光：沿左上圆角一道短弧，再点一个小圆点 */
internal fun DrawScope.candyShine(radius: Float, inset: Float = 4.5.dp.toPx(), w: Float = 2.2.dp.toPx(), alpha: Float = .62f) {
    val r = (radius - inset).coerceAtLeast(2f)
    val box = Size(r * 2, r * 2)
    drawArc(Color.White, 196f, 46f, false, Offset(inset, inset), box, alpha = alpha, style = Stroke(w, cap = StrokeCap.Round))
    val a = Math.toRadians(262.0)
    drawCircle(Color.White, w * .55f, Offset(inset + r + (r * Math.cos(a)).toFloat(), inset + r + (r * Math.sin(a)).toFloat()), alpha = alpha)
}

/** 手画的圆角框：四个角不一样圆，边有一点点弯。越小的东西抖得越少 */
internal class WobbleShape(private val r: Dp, private val amp: Dp = 1.4.dp) : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val rr = with(density) { r.toPx() }.coerceAtMost(size.minDimension / 2)
        val a = with(density) { amp.toPx() }.coerceAtMost(size.minDimension * .035f)
        val w = size.width; val h = size.height
        val r1 = rr; val r2 = rr * .84f; val r3 = rr * 1.0f; val r4 = rr * .9f
        return Outline.Generic(Path().apply {
            moveTo(r1, a * .9f)
            quadraticBezierTo(w * .45f, -a * .35f, w - r2, a * .5f)
            quadraticBezierTo(w - a * .3f, a * .3f, w - a * .5f, r2)
            quadraticBezierTo(w + a * .2f, h * .55f, w - a, h - r3)
            quadraticBezierTo(w - a * .8f, h - a * .2f, w - r3, h - a * .4f)
            quadraticBezierTo(w * .5f, h + a * .2f, r4, h - a)
            quadraticBezierTo(a * .4f, h - a * .7f, a * .2f, h - r4)
            quadraticBezierTo(a * 1.1f, h * .5f, a * .4f, r1)
            quadraticBezierTo(a * .5f, a * .8f, r1, a * .9f)
            close()
        })
    }
    override fun equals(other: Any?) = other is WobbleShape && other.r == r && other.amp == amp
    override fun hashCode() = r.hashCode() * 31 + amp.hashCode()
}

/** 右下角的网点，越靠角越大 */
internal fun Modifier.halftone(color: Color, reach: Dp = 64.dp, step: Dp = 5.dp, max: Dp = 1.7.dp): Modifier = drawWithCache {
    val s = step.toPx(); val m = max.toPx(); val rch = reach.toPx().coerceAtMost(size.width)
    val pts = ArrayList<Pair<Offset, Float>>()
    var row = 0; var y = size.height - s * .4f
    while (y > 0f && size.height - y < rch) {
        var x = size.width - s * .4f - if (row % 2 == 0) 0f else s / 2
        while (x > 0f) {
            val f = 1f - ((size.width - x) + (size.height - y) * 1.3f) / rch
            if (f <= 0f) break
            pts += Offset(x, y) to m * f
            x -= s
        }
        y -= s * .87f; row++
    }
    onDrawBehind { pts.forEach { (o, r) -> drawCircle(color, r, o) } }
}

/** 线条风的「套色没对准」：色块往右下错开 d，细线框在原位 */
internal fun Modifier.offPrint(shape: Shape, tint: Color, ink: Color, d: Dp = 2.5.dp, w: Dp = 1.1.dp): Modifier = drawBehind {
    val off = d.toPx()
    val o = shape.createOutline(Size(size.width - off, size.height - off), layoutDirection, this)
    translate(off, off) { drawOutline(o, tint) }
    val i = w.toPx() / 2
    if (ink.alpha > 0f) translate(i, i) {
        drawOutline(shape.createOutline(Size(size.width - off - i * 2, size.height - off - i * 2), layoutDirection, this), ink, style = Stroke(w.toPx()))
    }
}

// ---------------- 场景相框 ----------------

/** 相框里面那圈的圆角 */
internal fun stageInnerRadius(k: MdKind): Dp = when (k) { MdKind.COMIC -> 8.dp; MdKind.LINE -> 3.dp; else -> 18.dp }

/** 相框外圈（画在场景下面），线条风的胶带画在场景上面；节日装饰挂在同样的角上，那天就不贴胶带 */
@Composable
internal fun Modifier.stageFrame(tape: Boolean = true): Modifier {
    val dark = isSystemInDarkTheme()
    return when (Md.kind) {
        MdKind.COMIC -> {
            val ink = mdOutline(); val shape = RoundedCornerShape(14.dp)
            this.hardShadow(shape, ink, 3.dp, 3.dp).clip(shape).background(if (dark) Color(0xFFF6EEE4) else Color.White).border(3.dp, ink, shape)
        }
        MdKind.LINE -> {
            val ink = penInk(); val tint = penTint(a = .5f); val shape = RoundedCornerShape(6.dp)
            this.drawWithContent { drawContent(); if (tape) washiTape(tint, Color.White) }.clip(shape).background(if (dark) P.card else Color.White).border(1.1.dp, ink.copy(alpha = .75f), shape)
        }
        else -> this.drawWithCache {
            // 花边饼干：一圈小圆弧，下沿颜色深一点，每个圆弧里扎一个小孔
            val r = 5.4.dp.toPx(); val ins = r + .6.dp.toPx()
            val base = RoundRect(Rect(ins, ins, size.width - ins, size.height - ins - 1.5.dp.toPx()), CornerRadius(24.dp.toPx()))
            val ring = Path().apply { addRoundRect(base) }
            val pm = PathMeasure().apply { setPath(ring, true) }
            val n = (pm.length / (r * 1.62f)).roundToInt()
            val pts = List(n) { pm.getPosition(pm.length * it / n) }
            val drop = 1.6.dp.toPx(); val hole = .9.dp.toPx()
            onDrawBehind {
                pts.forEach { drawCircle(CookieEdge, r, Offset(it.x, it.y + drop)) }
                pts.forEach { drawCircle(Cookie, r, it) }
                drawPath(ring, Cookie)
                pts.forEach { drawCircle(CookieHole, hole, it) }
            }
        }
    }
}

/** 手账胶带：斜贴在上面两个角，半透明、带浅色斜纹，两头是锯齿 */
private fun DrawScope.washiTape(tint: Color, stripe: Color) {
    fun tape(cx: Float, cy: Float, deg: Float) = withTransform({ rotate(deg, Offset(cx, cy)) }) {
        val w = 46.dp.toPx(); val h = 13.dp.toPx(); val x0 = cx - w / 2; val y0 = cy - h / 2; val t = 1.6.dp.toPx()
        val body = Path().apply {
            moveTo(x0, y0); lineTo(x0 + w, y0)
            for (i in 0 until 4) { lineTo(x0 + w - t, y0 + h * (i + .5f) / 4); lineTo(x0 + w, y0 + h * (i + 1) / 4) }
            lineTo(x0, y0 + h)
            for (i in 3 downTo 0) { lineTo(x0 + t, y0 + h * (i + .5f) / 4); lineTo(x0, y0 + h * i / 4) }
            close()
        }
        drawPath(body, tint, alpha = .94f)
        clipPath(body) {
            var x = x0 - h
            while (x < x0 + w) { drawLine(stripe, Offset(x, y0 + h), Offset(x + h, y0), 2.2.dp.toPx(), alpha = .5f); x += 7.dp.toPx() }
        }
    }
    tape(9.dp.toPx(), 7.dp.toPx(), -40f); tape(size.width - 9.dp.toPx(), 7.dp.toPx(), 40f)
}

/**
 * 相框内沿：画在场景上面。Unity 的 SurfaceView 不吃 Compose 的圆角裁剪，四个角会是直角戳出圆角框；
 * 这里把圆角外面用相框的颜色涂实、再描一圈内沿，场景边缘就完整收进框里，不留缝也不出界。
 */
@Composable
internal fun StageMask(modifier: Modifier) {
    val k = Md.kind
    val dark = isSystemInDarkTheme()
    val frame = when (k) { MdKind.COMIC -> if (dark) Color(0xFFF6EEE4) else Color.White; MdKind.LINE -> if (dark) P.card else Color.White; else -> Cookie }
    val line = when (k) { MdKind.COMIC -> Color(0xFF3B2A2A); MdKind.LINE -> penInk().copy(alpha = .75f); else -> CreamLipLine }
    val lipW = when (k) { MdKind.COMIC -> 2.4.dp; MdKind.LINE -> 1.1.dp; else -> 3.dp }
    Canvas(modifier) {
        val r = stageInnerRadius(k).toPx(); val lip = lipW.toPx()
        drawPath(Path().apply {
            fillType = PathFillType.EvenOdd
            addRect(Rect(0f, 0f, size.width, size.height))
            addRoundRect(RoundRect(0f, 0f, size.width, size.height, CornerRadius(r)))
        }, frame)
        if (k == MdKind.CREAM) drawRoundRect(CookieEdge, Offset(.8.dp.toPx(), .8.dp.toPx()), Size(size.width - 1.6.dp.toPx(), size.height - 1.6.dp.toPx()), CornerRadius(r - .8.dp.toPx()), style = Stroke(1.8.dp.toPx()))
        val i = if (k == MdKind.CREAM) 1.dp.toPx() + lip / 2 else lip / 2
        drawRoundRect(line, Offset(i, i), Size(size.width - i * 2, size.height - i * 2), CornerRadius((r - i).coerceAtLeast(0f)), style = Stroke(lip))
    }
}

/** 场景上面的小牌。night = 场景是晚上，字是浅色；accent = 场景名那块 */
@Composable
internal fun Modifier.stageTag(radius: Dp, night: Boolean, accent: Boolean): Modifier = when (Md.kind) {
    MdKind.COMIC -> {
        val shape = WobbleShape(radius.coerceAtMost(11.dp), .9.dp); val ink = Color(0xFF3B2A2A)
        this.hardShadow(shape, ink, 2.dp, 2.dp).clip(shape).background(if (night) Color(0xFF4A3836) else if (accent) MdYellow else Color.White)
            .border(2.dp, if (night) Color(0xFFFFF6E8) else ink, shape)
    }
    MdKind.LINE -> {
        val shape = RoundedCornerShape(radius.coerceAtMost(6.dp))
        this.clip(shape).background(if (night) Color(0xCC2B2530) else Color(0xF2FFFFFF)).border(1.dp, if (night) Color(0xB3FFFFFF) else PenInk.copy(alpha = .7f), shape)
    }
    else -> {
        val shape = RoundedCornerShape(radius)
        this.creamPuff(shape, if (night) CreamTone(Color(0xF25E463E), Color(0xFF3F2C27), Color.Transparent)
            else if (accent) CreamTone(Color(0xFFFFEFD2), Color(0xFFE2B778), Color.Transparent) else CreamTone(Color(0xF7FFFDF8), Color(0xFFE9CFAE), Color.Transparent), lip = 2.dp, elevation = 2.dp)
    }
}

/** 小标签、选中卡片上的主题色字：漫画风浅色模式底是黄的，主题色压不住，用墨色 */
@Composable
internal fun tagInk(accent: Color = P.mintDeep): Color = if (Md.kind == MdKind.COMIC && !isSystemInDarkTheme()) MdInk else accent

// ---------------- 底栏 ----------------

/** 奶油底栏：上沿一排裱花，鼓到内容上面一点点 */
internal fun DrawScope.drawCreamBar(dark: Boolean, card: Color, up: Boolean = true) {
    val face = if (dark) card else Color(0xFFFFFDF9)
    val edge = if (dark) Color(0xFF3A4945) else Color(0xFFEBCFAA)
    val n = (size.width / 21.dp.toPx()).roundToInt().coerceAtLeast(6)
    val step = size.width / n; val r = step * .56f; val lineW = 1.8.dp.toPx()
    val y0 = if (up) r * .28f else size.height - r * .28f
    for (i in 0..n) drawCircle(edge, r + lineW, Offset(i * step, y0))
    drawRect(face, Offset(0f, if (up) y0 - r * .1f else 0f), Size(size.width, size.height - y0.let { if (up) it - r * .1f else r * .18f }))
    for (i in 0..n) drawCircle(face, r, Offset(i * step, y0))
}

/** 底栏一格。奶油：选中的下面垫一团主题色奶油；漫画：贴纸，选中的换黄底、歪一下、冒三道线；线条：没选中只有线，选中的填上色 */
@Composable
internal fun RowScope.StyleNavItem(selected: Boolean, label: String, icon: StyleIcon, onClick: () -> Unit) {
    val k = Md.kind
    val p = P
    val dark = isSystemInDarkTheme()
    val lift by androidx.compose.animation.core.animateDpAsState(if (!selected || k == MdKind.LINE) 0.dp else if (k == MdKind.COMIC) (-3).dp else (-2).dp,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f), label = "lift")
    val fg = when {
        !selected -> p.sub
        k == MdKind.COMIC -> mdOutline()
        k == MdKind.LINE -> p.ink
        else -> p.mintDeep
    }
    val ink = mdOutline()
    Column(
        Modifier.weight(1f).fillMaxHeight().mdPressable(RoundedCornerShape(16.dp), onClick = onClick).semantics { this.selected = selected }.padding(top = 5.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
    ) {
        Box(Modifier.size(56.dp, 37.dp).offset(y = lift), contentAlignment = Alignment.Center) {
            when (k) {
                MdKind.COMIC -> {
                    if (selected) {
                        val shape = WobbleShape(11.dp, 1.2.dp)
                        Box(Modifier.size(46.dp, 37.dp).graphicsLayer { rotationZ = -5f }.hardShadow(shape, ink, 2.dp, 2.dp).clip(shape).background(MdYellow)
                            .halftone(Color(0xFFF2AC1E), 34.dp, 4.dp, 1.4.dp).border(2.2.dp, ink, shape))
                        Canvas(Modifier.fillMaxSize()) {
                            val w = 2.dp.toPx(); val c = Offset(size.width - 6.dp.toPx(), 9.dp.toPx())
                            fun ray(a: Double, r0: Float, r1: Float) = drawLine(ink, Offset(c.x + (r0 * Math.cos(a)).toFloat(), c.y + (r0 * Math.sin(a)).toFloat()),
                                Offset(c.x + (r1 * Math.cos(a)).toFloat(), c.y + (r1 * Math.sin(a)).toFloat()), w, StrokeCap.Round)
                            listOf(-.95, -.35, .25).forEach { ray(it, 4.dp.toPx(), 8.5.dp.toPx()) }
                        }
                    }
                    StyleIconView(icon, null, 29.dp, Modifier.graphicsLayer { rotationZ = if (selected) -5f else 0f })
                }
                MdKind.LINE -> StyleIconView(icon, null, 29.dp, plain = !selected)
                else -> {
                    if (selected) Box(Modifier.size(54.dp, 37.dp).creamPuff(CircleShape, CreamTone(p.mintSoft, lerp(p.mintSoft, p.mint, if (dark) .3f else .34f), Color.Transparent), lip = 2.5.dp, elevation = 0.dp)
                        .drawBehind { candyShine(size.height / 2, 4.dp.toPx(), 2.dp.toPx(), if (dark) .3f else .9f) })
                    StyleIconView(icon, null, 30.dp, Modifier.offset(y = (-1).dp))
                }
            }
        }
        Text(label, Modifier.padding(top = 2.dp), fontSize = 11.sp, color = fg, fontWeight = if (selected) FontWeight.Bold else FontWeight.Normal)
        if (k == MdKind.LINE && selected) Box(Modifier.padding(top = 1.dp).size(14.dp, 3.dp).clip(CircleShape).background(p.mint))
    }
}

// ---------------- 首页的功能入口、喂食饮水换装 ----------------

/** 功能入口的底：奶油是四种口味的马卡龙，漫画是四色贴纸格，线条没有底、只有图标 */
@Composable
internal fun StyleTile(icon: StyleIcon, desc: String, flavor: Int, art: @Composable (Dp) -> Unit = { StyleIconView(icon, null, it) }) {
    val dark = isSystemInDarkTheme()
    val p = P
    Box(Modifier.size(54.dp).clearAndSetSemantics { }, contentAlignment = Alignment.Center) {
        when (Md.kind) {
            MdKind.COMIC -> {
                val ink = mdOutline(); val shape = WobbleShape(12.dp)
                val c = listOf(Color(0xFFFFE27A), Color(0xFFA9DDFB), Color(0xFFBFE8A6), Color(0xFFFFB0A6))[flavor % 4]
                val d = listOf(Color(0xFFF5BE3A), Color(0xFF5FB4EC), Color(0xFF84C766), Color(0xFFF0776A))[flavor % 4]
                Box(Modifier.size(51.dp).offset(x = (-1).dp, y = (-1).dp).hardShadow(shape, ink, 3.dp, 3.dp).clip(shape).background(c).halftone(d, 56.dp, 4.6.dp, 1.9.dp).border(2.4.dp, ink, shape))
                Box(Modifier.offset(x = (-1).dp, y = (-1).dp)) { art(37.dp) }
            }
            MdKind.LINE -> art(44.dp)
            else -> {
                val c = if (dark) listOf(Color(0xFF6B5636), p.mintSoft, Color(0xFF6A424C), Color(0xFF3C5568))[flavor % 4]
                    else listOf(Color(0xFFFFE9B8), p.mintSoft, Color(0xFFFFD9E0), Color(0xFFD9ECFC))[flavor % 4]
                val l = if (dark) lerp(c, Color.Black, .35f) else listOf(Color(0xFFF2C877), lerp(p.mintSoft, p.mint, .45f), Color(0xFFF5AFBE), Color(0xFFA6CFF0))[flavor % 4]
                Box(Modifier.size(54.dp).creamPuff(RoundedCornerShape(19.dp), CreamTone(c, l, Color.Transparent), lip = 4.dp, elevation = 2.dp)
                    .drawBehind { candyShine(19.dp.toPx(), 5.dp.toPx(), 2.4.dp.toPx(), if (dark) .25f else .9f) })
                Box(Modifier.offset(y = (-1.5).dp)) { art(37.dp) }
            }
        }
    }
}

/** 喂食 / 饮水 / 换装：左边小图、右边字，大小位置和像素按钮一样，换成当前风格的画法 */
@Composable
internal fun BoxScope.StyleQuickButton(label: String, icon: StyleIcon, flavor: Int) {
    val dark = isSystemInDarkTheme()
    val face = listOf(Color(0xFFFFE0AE), Color(0xFFCBE7FC), Color(0xFFFFD3DD))[flavor]
    val deep = listOf(Color(0xFFF0B568), Color(0xFF8DC4EE), Color(0xFFF2A0B4))[flavor]
    when (Md.kind) {
        MdKind.COMIC -> {
            val ink = mdOutline(); val shape = WobbleShape(9.dp, 1.dp)
            Box(Modifier.fillMaxSize().padding(end = 2.dp, bottom = 2.dp).hardShadow(shape, ink, 2.dp, 2.dp).clip(shape).background(lerp(face, deep, .35f)).halftone(deep, 60.dp, 4.6.dp, 1.8.dp).border(2.dp, ink, shape))
            StyleIconView(icon, null, 27.dp, Modifier.align(Alignment.CenterStart).padding(start = 9.dp))
        }
        MdKind.LINE -> {
            Box(Modifier.fillMaxSize().offPrint(RoundedCornerShape(9.dp), if (dark) lerp(deep, P.card, .68f) else lerp(face, Color.White, .25f), penInk()))
            StyleIconView(icon, null, 25.dp, Modifier.align(Alignment.CenterStart).padding(start = 10.dp), plain = true)
        }
        else -> {
            Box(Modifier.fillMaxSize().creamPuff(RoundedCornerShape(15.dp), CreamTone(face, deep, Color.Transparent), lip = 3.5.dp, elevation = 0.dp).drawBehind { candyShine(15.dp.toPx(), 4.dp.toPx(), 2.dp.toPx(), .85f) })
            StyleIconView(icon, null, 28.dp, Modifier.align(Alignment.CenterStart).padding(start = 9.dp, bottom = 3.dp))
        }
    }
    Text(label, Modifier.align(Alignment.CenterEnd).padding(end = 14.dp, bottom = if (Md.kind == MdKind.CREAM) 3.dp else 2.dp),
        fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = if (Md.kind == MdKind.LINE) P.ink else if (Md.kind == MdKind.COMIC) MdInk else CreamInk)
}
