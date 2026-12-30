package com.mengding.app.ui

import android.graphics.Bitmap
import androidx.compose.foundation.Image
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Outline
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt

/**
 * 像素风（MdKind.PIXEL）的图标和木框。
 * 图标、包角都是代码里的字符网格：一个字符一格，字符对应调色板里的颜色，'.' 是透明。
 * 屏幕上一格固定是整数个像素（约 1.5dp），所以图标、木框、底栏的「像素」一样大，边缘不会糊。
 * 主题色只换 h / m / n（亮、中、暗）和爱心的 p，各种配色共用同一套画法。
 */

/** 一格占几个屏幕像素：约 1.5dp，取整 */
internal fun pxCellOf(density: Float): Int = (1.5f * density).roundToInt().coerceAtLeast(1)
internal val Density.pxCell: Float get() = pxCellOf(density).toFloat()

/** n 格是多少 dp（换回像素正好是整数） */
@Composable
internal fun pxCells(n: Int): Dp { val d = LocalDensity.current.density; return (n * pxCellOf(d) / d).dp }

internal val PxLine = Color(0xFF4A2B1D)          // 外描边：深木色，不用纯黑
private val PxLineDeep = Color(0xFF1D0B08)       // 底栏木板上的图标描边
private val PxBarLine = Color(0xFF2B150D)
internal val PxPaperHi = Color(0xFFFDF2D9)
internal val PxPaperLo = Color(0xFFD9B688)
internal val PxInk = Color(0xFF3A2C36)           // 羊皮纸上的字
internal val PxInkSoft = Color(0xFF7A6472)
internal val PxLineSoft = Color(0xFF8A5636)      // 没选中的小按钮用浅一点的木色
internal val PxInkPink = Color(0xFFD9587E)
private val PxNightLine = Color(0xFF1B2340)

class PxArt(vararg val rows: String) {
    val w = rows[0].length
    val h = rows.size
}

internal object PxPalette {
    private val base: Map<Char, Long> = mapOf(
        'C' to 0xFFF4DEBC, 'H' to 0xFFFDF2D9, 'S' to 0xFFCBA77A, 'F' to 0xFFFDF6EA, 'd' to 0xFFE3C79A,   // 纸、米饭
        'G' to 0xFFF8C753, 'g' to 0xFFC78A35, 'W' to 0xFFFFF3B8,                                         // 金
        'L' to 0xFFC48B5C, 'b' to 0xFF8A5636, 'B' to 0xFF6B3F27, 'a' to 0xFFA8806C,                      // 木、猫耳
        'q' to 0xFFFFC2D4, 'P' to 0xFFD9628A, 'r' to 0xFFD6523F, 'R' to 0xFFA8332A,                      // 粉、红
        'V' to 0xFFCFEAFF, 'u' to 0xFF6FB6F2, 'U' to 0xFF3F86D0, 'e' to 0xFF2E3A5C,                      // 蓝
        'w' to 0xFFDDD2FF, 'v' to 0xFFB9A7FB, 'x' to 0xFF8C7AE0,                                         // 手柄紫
    )
    /** 配色 → 亮、中、暗、爱心 */
    private val themes: Map<String, List<Long>> = mapOf(
        "classic" to listOf(0xFFB6F3D6, 0xFF78D3AD, 0xFF4FA886, 0xFFFF8FB0),
        "a" to listOf(0xFFCDEAFF, 0xFF74BFF0, 0xFF3F8FCC, 0xFFFF8FB0),
        "b" to listOf(0xFFFFDCB8, 0xFFF5A362, 0xFFCF7432, 0xFFFF7F8F),
        "d" to listOf(0xFFFFF0A8, 0xFFEFC23A, 0xFFB88A14, 0xFFF58A6A),
        "e" to listOf(0xFFE4DCFF, 0xFFAD9CF2, 0xFF7F6CD6, 0xFFFF9FC0),
        "pink" to listOf(0xFFFFD9E3, 0xFFF29BB2, 0xFFC96482, 0xFFFF7F9C),
    )
    fun hasTheme(key: String) = key in themes
    fun known(c: Char) = c == '.' || c == 'K' || c in "hmnp" || c in base

    fun of(theme: String, line: Color): Map<Char, Color> {
        val t = themes[theme] ?: themes.getValue("classic")
        val m = base.mapValues { Color(it.value) }.toMutableMap()
        m['K'] = line
        "hmnp".forEachIndexed { i, c -> m[c] = Color(t[i]) }
        // 软萌主色就是紫的，手柄改粉，免得和主题色混在一起
        if (theme == "e") { m['w'] = Color(0xFFFFD9E8); m['v'] = Color(0xFFF7B3CF); m['x'] = Color(0xFFD983AB) }
        return m
    }

    fun bitmap(art: PxArt, pal: Map<Char, Color>): ImageBitmap {
        val px = IntArray(art.w * art.h)
        art.rows.forEachIndexed { y, r -> r.forEachIndexed { x, c -> px[y * art.w + x] = pal[c]?.toArgb() ?: 0 } }
        return Bitmap.createBitmap(px, art.w, art.h, Bitmap.Config.ARGB_8888).asImageBitmap()
    }
}

/** 按原格数画一个像素图标（大小由格数定，不拉伸）。tint 给单色图标用；off = 没点亮，整个变灰 */
@Composable
fun PxIcon(art: PxArt, desc: String?, modifier: Modifier = Modifier, line: Color = PxLine, tint: Color? = null, off: Boolean = false) {
    val theme = LocalUiTheme.current.key
    val dark = isSystemInDarkTheme()
    val bmp = remember(art, theme, line, off, dark) {
        var pal = PxPalette.of(theme, line)
        if (off) pal = pal.mapValues { (c, v) ->
            if (c == 'K') (if (dark) Color(0xFF6E7796) else Color(0xFFB79A7C))
            else lerp(if (dark) Color(0xFF3F4B70) else Color(0xFFE6D2B0), v, 0.12f)
        }
        PxPalette.bitmap(art, pal)
    }
    Image(bmp, desc, modifier.size(pxCells(art.w), pxCells(art.h)), contentScale = ContentScale.FillBounds,
        colorFilter = tint?.let { ColorFilter.tint(it) }, filterQuality = FilterQuality.None)
}

// ---------------- 九宫格木框 ----------------

/** corner：左上角的格子（'.' 挖空，'_' 用边和底色）；edge：从外到里每格边的颜色 */
internal class PxFrame(val corner: List<String>, val edge: String, colors: Map<Char, Long>) {
    val color: Map<Char, Color> = colors.mapValues { Color(it.value) }
    val n = corner.size
}

internal object PxFrames {
    private val wood = mapOf(
        'K' to 0xFF4A2B1D, 'L' to 0xFFC48B5C, 'D' to 0xFF5B3726, 'E' to 0xFFDAAB7C, 'M' to 0xFF925A3B,
        'N' to 0xFF5B3726, 'i' to 0xFFA36946, 't' to 0xFFDBA878, 'z' to 0xFF5A3121, 'q' to 0xFFA58A78,
    )
    /** 卡片、弹窗、首页四个入口：细木条加包角 */
    val panel = PxFrame(listOf(
        ".KKKKKK_",
        "KtiLKDL_",
        "KiMLKDD_",
        "KLLMKEE_",
        "KKKKiE__",
        "KDDEE___",
        "KLDE____",
        "________"), "KLDE", wood)
    /** 宠物场景的相框：宽木条，四角铆钉 */
    val scene = PxFrame(listOf(
        ".KKKKKKK",
        "KLLLLLLK",
        "KLMNMLzK",
        "KMNqNMzK",
        "KLMNMMzK",
        "KLMMMzzK",
        "KzzzzzzK",
        "KKKKKKKK"), "KLMMNK", wood)
    /** 底栏选中的金框 */
    val gold = PxFrame(listOf(
        ".KKKKK___",
        "KWGgKW___",
        "KGGgKG___",
        "KgggKg___",
        "KKKKK____",
        "KWGg_____",
        "_________",
        "_________",
        "_________"), "KWGg", mapOf('K' to 0xFF1D0B08, 'W' to 0xFFFFF3B8, 'G' to 0xFFF8C753, 'g' to 0xFFC78A35))
    /** 底栏两头的铆钉包角（和相框同一种，颜色深一档） */
    val cap = PxFrame(listOf("K" + scene.corner[0].drop(1)) + scene.corner.drop(1), "",
        wood + mapOf('K' to 0xFF2B150D, 'N' to 0xFF4D2917, 'q' to 0xFFC9A58E))
}

/** 画木框：先底色，再四边，最后四个角 */
internal fun DrawScope.drawPxFrame(f: PxFrame, fill: Color, s: Float = pxCell) {
    val w = size.width; val h = size.height; val e = f.edge.length; val n = f.n
    drawRect(fill, Offset(e * s, e * s), Size((w - 2 * e * s).coerceAtLeast(0f), (h - 2 * e * s).coerceAtLeast(0f)))
    f.edge.forEachIndexed { i, ch ->
        val c = f.color.getValue(ch); val o = i * s
        val lw = (w - 2 * n * s).coerceAtLeast(0f); val lh = (h - 2 * n * s).coerceAtLeast(0f)
        drawRect(c, Offset(n * s, o), Size(lw, s)); drawRect(c, Offset(n * s, h - o - s), Size(lw, s))
        drawRect(c, Offset(o, n * s), Size(s, lh)); drawRect(c, Offset(w - o - s, n * s), Size(s, lh))
    }
    for (y in 0 until n) {
        var x = 0
        while (x < n) {
            val c = f.cell(x, y, fill)
            var x1 = x + 1
            while (x1 < n && f.cell(x1, y, fill) == c) x1++
            if (c != null) {
                val l = x * s; val len = (x1 - x) * s; val t = y * s
                for (ox in floatArrayOf(l, w - l - len)) for (oy in floatArrayOf(t, h - t - s)) drawRect(c, Offset(ox, oy), Size(len, s))
            }
            x = x1
        }
    }
}

private fun PxFrame.cell(x: Int, y: Int, fill: Color): Color? = when (val ch = corner[y][x]) {
    '.' -> null
    '_' -> { val i = minOf(x, y); if (i < edge.length) color.getValue(edge[i]) else fill }
    else -> color.getValue(ch)
}

/** 四角各缺一格的方块：木框、按钮、小牌的外形（投影、裁切、涟漪都用它） */
internal object PxNotch : Shape {
    override fun createOutline(size: Size, layoutDirection: LayoutDirection, density: Density): Outline {
        val s = density.pxCell
        if (size.width < 2 * s || size.height < 2 * s) return Outline.Rectangle(Rect(Offset.Zero, size))
        val w = size.width; val h = size.height
        return Outline.Generic(Path().apply {
            moveTo(s, 0f); lineTo(w - s, 0f); lineTo(w - s, s); lineTo(w, s); lineTo(w, h - s); lineTo(w - s, h - s)
            lineTo(w - s, h); lineTo(s, h); lineTo(s, h - s); lineTo(0f, h - s); lineTo(0f, s); lineTo(s, s); close()
        })
    }
}

/** 往右下错开几格的硬投影 */
internal fun Modifier.pxShadow(cells: Int, alpha: Float): Modifier = drawBehind {
    val o = PxNotch.createOutline(size, layoutDirection, this)
    val d = cells * pxCell
    drawContext.transform.translate(d, d)
    drawPath((o as? Outline.Generic)?.path ?: Path().apply { addRect(Rect(Offset.Zero, size)) }, Color.Black.copy(alpha = alpha))
    drawContext.transform.translate(-d, -d)
}

/** 小牌 / 按钮：一格描边、上沿高光、下沿厚边 */
internal fun Modifier.pxPlate(fill: Color, line: Color = PxLine, hi: Color = lerp(fill, Color.White, 0.45f), lo: Color = lerp(fill, Color.Black, 0.25f),
                              loCells: Int = 1): Modifier = drawBehind {
    val s = pxCell; val w = size.width; val h = size.height
    // 描边只画四条边：fill 可能是半透明的（深色模式的浅主色），底下不能垫深色
    drawRect(line, Offset(s, 0f), Size(w - 2 * s, s)); drawRect(line, Offset(s, h - s), Size(w - 2 * s, s))
    drawRect(line, Offset(0f, s), Size(s, h - 2 * s)); drawRect(line, Offset(w - s, s), Size(s, h - 2 * s))
    drawRect(fill, Offset(s, s), Size(w - 2 * s, h - 2 * s))
    drawRect(hi, Offset(s, s), Size(w - 2 * s, s))
    drawRect(lo, Offset(s, h - s - loCells * s), Size(w - 2 * s, loCells * s))
}

/** 羊皮纸小牌；night = 夜里用的夜蓝小牌 */
internal fun Modifier.pxPaper(night: Boolean = false): Modifier =
    if (night) pxPlate(MdNight, PxNightLine, Color(0xFF55648F), Color(0xFF222C49))
    else pxPlate(MdParchment, PxLine, PxPaperHi, PxPaperLo)

// ---------------- 首页入口 ----------------

/** 首页组件的图标：包角小木框里放一个像素图标 */
@Composable
fun PxTile(art: PxArt, desc: String?) {
    Box(Modifier.size(pxCells(36)).pxShadow(1, 0.2f).drawBehind { drawPxFrame(PxFrames.panel, MdParchment) },
        contentAlignment = Alignment.Center) { PxIcon(art, desc) }
}

// ---------------- 底栏 ----------------

/** 木板底：上沿亮边，每 14 格一条板缝，板上有零星木纹。整块画满，手势条下面也是木板 */
internal fun DrawScope.drawPxPlanks(top: Boolean = true) {
    val s = pxCell; val w = size.width; val h = size.height
    fun row(i: Int) = if (top) i * s else h - (i + 1) * s
    drawRect(MdWoodDark)
    val rows = (h / s).toInt() + 1; val cols = (w / s).toInt() + 1
    var seam = 17
    while (seam < rows) {
        drawRect(Color(0xFF4D3020), Offset(0f, row(seam)), Size(w, s))
        drawRect(Color(0xFF674430), Offset(0f, row(seam + 1)), Size(w, s))
        seam += 14
    }
    // 木纹：位置按格子算，每次画都一样
    var y = 8; var r = 7
    while (y < rows) {
        var x = 6 + (r * 13) % 23
        while (x < cols) {
            r = (r * 37 + 11) % 101
            val len = 4 + r % 9
            drawRect(if (r % 2 == 0) Color(0xFF654230) else Color(0xFF52331F), Offset(x * s, row(y)), Size(len * s, s))
            x += len + 17 + r % 29
        }
        y += if ((y - 8) % 14 == 6) 8 else 3
    }
    // 上沿
    listOf(PxBarLine, Color(0xFFC98F60), Color(0xFFA8704A), Color(0xFF7A4D32), Color(0xFF3F2417))
        .forEachIndexed { i, c -> drawRect(c, Offset(0f, row(i)), Size(w, s)) }
}

/** 底栏：木板 + 两头比木板高出一格的铆钉包角 */
internal fun DrawScope.drawPxBar() {
    drawPxPlanks()
    val s = pxCell; val f = PxFrames.cap
    f.corner.forEachIndexed { y, r ->
        r.forEachIndexed { x, ch ->
            val c = f.color.getValue(ch); val t = (y - 1) * s
            drawRect(c, Offset(x * s, t), Size(s, s)); drawRect(c, Offset(size.width - (x + 1) * s, t), Size(s, s))
        }
    }
}

/** 底栏一格：没选中是木板上的彩色小物；选中套金框、抬高一点，字变金色 */
@Composable
internal fun RowScope.PxNavItem(selected: Boolean, label: String, art: PxArt, onClick: () -> Unit) {
    val lift by androidx.compose.animation.core.animateFloatAsState(if (selected) 1f else 0f,
        androidx.compose.animation.core.spring(dampingRatio = 0.5f), label = "lift")
    Box(
        Modifier.weight(1f).fillMaxHeight().semantics { this.selected = selected }
            .mdPressable(RectangleShape, pixelBlockDp = 3f, onClick = onClick),
    ) {
        Box(
            Modifier.align(Alignment.TopCenter).offset { IntOffset(0, -pxCellOf(density)) }.size(pxCells(29), pxCells(25))
                .then(if (selected) Modifier.drawBehind {
                    drawPxFrame(PxFrames.gold, MdParchment)
                    val s = pxCell
                    drawRect(Color(0xFFDFC094), Offset(5 * s, 4 * s), Size(size.width - 10 * s, s))   // 框里上沿的影子
                } else Modifier),
            contentAlignment = Alignment.Center,
        ) {
            // 没选中时往下放：三个图标的底边对齐
            PxIcon(art, null, Modifier.offset {
                IntOffset(0, ((1f - lift) * (12f - art.h / 2f) * pxCell).roundToInt())
            }, line = PxLineDeep)
        }
        PxBarLabel(label, if (selected) MdGold else MdParchment, selected, Modifier.align(Alignment.BottomCenter).padding(bottom = 6.dp))
    }
}

/** 木板上的字：四周描一圈深色，不被木纹吃掉 */
@Composable
private fun PxBarLabel(text: String, color: Color, bold: Boolean, modifier: Modifier) {
    val weight = if (bold) FontWeight.Bold else FontWeight.Medium
    val w = with(LocalDensity.current) { 2.5.dp.toPx() }
    Box(modifier) {
        Text(text, Modifier.clearAndSetSemantics {}, color = PxBarLine, fontSize = 11.sp, fontWeight = weight, maxLines = 1,
            style = LocalTextStyle.current.copy(drawStyle = Stroke(w, join = StrokeJoin.Round)))
        Text(text, color = color, fontSize = 11.sp, fontWeight = weight, maxLines = 1)
    }
}

// ---------------- 图标 ----------------

object PxArts {
    /** 底栏「今日」：挂环日历，今天是一颗心 */
    val Today = PxArt(
        "....KK......KK....",
        "...KWGK....KWGK...",
        ".KKKGgKKKKKKGgKKK.",
        "KhhKGgKhhhhKGgKhhK",
        "KmmKGgKmmmmKGgKmmK",
        "KmmmKKmmmmmmKKmmnK",
        "KnnnnnnnnnnnnnnnnK",
        "KHHHHHHHHHHHHHHHSK",
        "KHCddCCCddCCCddCSK",
        "KHCddCCCddCCCddCSK",
        "KHCCCCCCCCCCCCCCSK",
        "KHCddCCCCpCpCCCCSK",
        "KHCddCCCpppppCCCSK",
        "KHCCCCCCCpppCCCCSK",
        "KHCCCCCCCCpCCCCCSK",
        "KSSSSSSSSSSSSSSSSK",
        ".KKKKKKKKKKKKKKKK.",
    )
    /** 底栏「商店」：红白棚小店 */
    val Shop = PxArt(
        ".KKKKKKKKKKKKKKKKK.",
        ".KrrrHHHrrrHHHrrrK.",
        "KrrrrCCCrrrCCCrrrrK",
        "KrrrrCCCrrrCCCrrrrK",
        "KRRRRSSSRRRSSSRRRRK",
        "KKKKKKKKKKKKKKKKKKK",
        "..KLHHHHHHHHHHHBK..",
        "..KLCCWGCCCCrrCBK..",
        "..KLCWGGgCCrHrRBK..",
        "..KLCGGGgCCrrrRBK..",
        ".KKKKKKKKKKKKKKKKK.",
        ".KLLLLLLLLLLLLLLBK.",
        ".KbbbbbbbbbbbbbbBK.",
        ".KbbBbbbbbBbbbbBBK.",
        ".KBBBBBBBBBBBBBBBK.",
        ".KKKKKKKKKKKKKKKKK.",
    )
    /** 底栏「我的」：戴铃铛的金猫 */
    val Me = PxArt(
        "..KKK...........KKK..",
        "..KWGK.........KGWK..",
        "..KgaGK.......KGagK..",
        "..KgaaGKKKKKKKGaagK..",
        "..KgaGGWWGWGWWGGagK..",
        "..KGGGGWWGWGWWGGGgK..",
        "..KGGGGGGGGGGGGGGgK..",
        ".KGGGGGGGGGGGGGGGGgK.",
        ".KGGGKKGGGGGGGKKGGgK.",
        "KKGGKGGKGGGGGKGGKGgKK",
        ".KGGGGGGGGGGGGGGGGgK.",
        "KKGppGGGKGKGKGGGppgKK",
        ".KgGGGGGGKGKGGGGGGgK.",
        "..KgGGGGGGGGGGGGGgK..",
        "...KRrrrrWGgrrrrRK...",
        "....KKKKKGgKKKKKK....",
        ".........KK..........",
    )
    /** 底栏「经期」：粉色的心 */
    val Period = PxArt(
        "...KKKK...KKKK...",
        "..KFqqpK.KFqqpK..",
        ".KFqpppPKFqpppPK.",
        "KFqpppppPqppppppK",
        "KFppppppppppppPPK",
        "KqpppppppppppppPK",
        "KqpppppppppppppPK",
        "KppppppppppppppPK",
        ".KpppppppppppPPK.",
        ".KppppppppppppPK.",
        "..KppppppppppPK..",
        "...KppppppppPK...",
        "....KppppppPK....",
        ".....KppppPK.....",
        "......KppPK......",
        ".......KPK.......",
        "........K........",
    )
    /** 便签：打勾的卷轴 */
    val Notes = PxArt(
        ".KKKKKKKKKKKKKKKKKKKK.",
        "KhhKhhhhhhhhhhhhhhKhnK",
        "KhmKmmmmmmmmmmmmmmKmnK",
        "KmnKnnnnnnnnnnnnnnKnnK",
        ".KKKhmmmmmmmmmmmmnKKK.",
        "...KhmbbmbbbbbbbmnK...",
        "...KhmbbmmmmmmmmmnK...",
        "...KhmmmmmmmmmmmmnK...",
        "...KhmbbmbbbbbbbmnK...",
        "...KhmbbmmmmmmmmmnK...",
        "...KhmmmmmmmmmmmmnK...",
        "...KhmbbmbbbbmmmmnK...",
        "...KhmbbmmmmmpmpmnK...",
        "...KhmmmmmmmmpppmnK...",
        ".KKKhmmmmmmmmmpmmnKKK.",
        "KhhKhhhhhhhhhhhhhhKhnK",
        "KhmKmmmmmmmmmmmmmmKmnK",
        "KmnKnnnnnnnnnnnnnnKnnK",
        ".KKKKKKKKKKKKKKKKKKKK.",
    )
    /** 解压游戏：手柄 */
    val Games = PxArt(
        "...KKKK........KKKK...",
        "..KwwwwKKKKKKKKwwwwK..",
        ".KwwvvvvvvvvvvvvvvvxK.",
        ".KwvvKKvvvvvvvvrrvvxK.",
        "KwvvvKKvvvvvvvvrrvvvxK",
        "KwvKKKKKKvvvvGGvvmmvxK",
        "KwvKKKKKKvvvvGGvvmmvxK",
        "KwvvvKKvvvvvvvvuuvvvxK",
        "KwvvvKKvvvvvvvvuuvvvxK",
        "KwvvvvvvvvvvvvvvvvvvxK",
        "KwvvvvxxxxxxxxxxvvvvxK",
        "KwvvvxKKKKKKKKKKxvvvxK",
        "KwvvxK..........KxvvxK",
        "KxvxK............KxvxK",
        ".KxxK............KxxK.",
        "..KK..............KK..",
    )
    /** 宠物部屋：小屋 */
    val Room = PxArt(
        ".........KKKK.........",
        "........KhhhhK.KKKK...",
        ".......KhmmmmhKKLbK...",
        "......KhmmKKmmnKLbK...",
        ".....KhmmKHHKmmnKbK...",
        "....KhmmKHCCCKmmnKK...",
        "...KhmmKHCCCCCKmmnK...",
        "..KhmmKHCppCppCKmmnK..",
        ".KhmmKHCCpppppCCKmmnK.",
        "KhmmKHCCCpppppCCCKmmnK",
        "KmmKCCCCCCpppCCCCSKmnK",
        ".KKKHCCCCCCpCCCCCSKKK.",
        "...KHCCCCCCCCCCCCSK...",
        "...KHCCKKKKKKKKCCSK...",
        "...KHCCKLbbbbBKCCSK...",
        "...KHCCKLbbbbBKCCSK...",
        "...KHCCKLbbGbBKCCSK...",
        "...KHCCKLbbbbBKCCSK...",
        "...KSSSKLbbbbBKSSSK...",
        "...KKKKKKKKKKKKKKKK...",
    )
    /** 提醒设置：双铃闹钟 */
    val Remind = PxArt(
        "..KKKK..........KKKK..",
        ".KWGGgK..KKKK..KWGGgK.",
        "KWGGgK...KGgK...KGGggK",
        "KGGgKKKKKKKKKKKKKKGggK",
        "KGgKKhhhhhmmmmmmnKKggK",
        ".KKKhhKKKKKKKKKKmnKKK.",
        "..KhhKHHHHHHHHHHKmnK..",
        ".KhhKHHHCCeeCCCCCKmnK.",
        ".KhmKHHCCCCCCCCCCKmnK.",
        ".KhKHHCCCCeeCCCCCCKnK.",
        ".KhKHCCCCCeeCCCCCCKnK.",
        ".KhKHCCCCCeeCCCCCCKnK.",
        ".KmKHeCCCCeeeeeCeSKnK.",
        ".KmKHCCCCCeeeeeCCSKnK.",
        ".KmKCCCCCCCCCCCCCSKnK.",
        ".KmmKCCCCCCCCCCCSKmnK.",
        ".KmmKCCCCCeeCCCSSKmnK.",
        "..KmmKCCCCCCCSSSKmnK..",
        "...KmmKKKKKKKKKKmnK...",
        "...KKnnnnnnnnnnnnKK...",
        "..KGgKKKKKKKKKKKKGgK..",
        "..KKK............KKK..",
    )
    /** 喝水：水滴 */
    val Water = PxArt(
        ".......KK.......",
        ".......KK.......",
        "......KVuK......",
        ".....KVuuuK.....",
        ".....KVuuuK.....",
        "....KVuuuuuK....",
        "...KVuuuuuuuK...",
        "...KVuuuuuuuK...",
        "..KVVuuuuuuuUK..",
        "..KVuuuuuuuuUK..",
        ".KVVuuuuuuuuUUK.",
        ".KVuuuuuuuuuUUK.",
        ".KVuuuuuuuuuUUK.",
        ".KuVuuuuuuuUUUK.",
        "..KuVuuuuuUUUK..",
        "...KUUUUUUUUK...",
        "....KKKKKKKK....",
    )
    /** 吃饭：一碗米饭 */
    val Meal = PxArt(
        ".....V...V.......",
        "....V...V........",
        ".....V...V.......",
        ".....KKKKKKK.....",
        "...KKFFFFFFFKK...",
        "..KFFFdFFFFFFFK..",
        ".KFFFFFFFFdFFFFK.",
        "KKKKKKKKKKKKKKKKK",
        "KqqppppppppppppPK",
        "KqqpppppFpppppPPK",
        ".KqppppFGFpppPPK.",
        ".KqpppppFppppPPK.",
        "..KppppppppPPPK..",
        "...KKPPPPPPPKK...",
        "....KPPPPPPPK....",
        "....KKKKKKKKK....",
    )
    /** 睡觉：月亮和星星 */
    val Sleep = PxArt(
        "......KKKKK......",
        "....KKGGGGK......",
        "...KWGGGgK....K..",
        "..KWGGGgK....KWK.",
        "..KWGGgK....KWWWK",
        ".KWGGGgK.....KWK.",
        ".KWGGGgK......K..",
        ".KWGGGGgK........",
        ".KWGGGGGgK......K",
        ".KGGGGGGGgKK..KKK",
        "..KGGGGGGGGgKKGgK",
        "..KGGGGGGGGGGGGK.",
        "...KGGGGGGGGGgK..",
        "....KKgGGGGgKK...",
        "......KKKKKK.....",
    )
    /** 今日小任务：小铃铛 */
    val Bell = PxArt(
        "........KKK........",
        "........KWK........",
        ".......KWGWK.......",
        ".....KKWGGGgKK.....",
        "....KWWGGGGGGgK....",
        "....KWGGGGGGGgK....",
        "...KWGGGGGGGGGgK...",
        "...KWGGGGGGGGGgK...",
        "...KWGGGGGGGGGgK...",
        "...KWGGGGGGGGGgK...",
        "...KWGGGGGGGGGgK...",
        "..KWGGGGGGGGGGGgK..",
        "..KGGGGGGGGGGGGgK..",
        ".KGGGGGGGGGGGGGGgK.",
        ".KgggggggggggggggK.",
        ".KKKKKKKKKKKKKKKKK.",
        "......KgGGGgK......",
        ".......KgggK.......",
        "........KKK........",
    )
    /** 今日心情：爱心 */
    val Mood = PxArt(
        "..KKKKKK.KKKKKK..",
        ".KqqqqqqKqqqqqPK.",
        "KqqqqqqqqqqqqqqPK",
        "KqqqqqqqqqqqqqqPK",
        "KqqqqqqqqqqqqqqPK",
        "KqqqqqqqqqqqqqqPK",
        "KqqqqqqqqqqqqqqPK",
        "KqqqqqqqqqqqqqqPK",
        ".KqqqqqqqqqqqqPK.",
        ".KqqqqqqqqqqqqPK.",
        "..KqqqqqqqqqqPK..",
        "...KPqqqqqqqPK...",
        "....KPPqqqPPK....",
        ".....KKPqPKK.....",
        ".......KPK.......",
        "........K........",
    )
    /** 陪你专注：星星 */
    val Focus = PxArt(
        "........K........",
        "........K........",
        ".......KWK.......",
        ".......KWK.......",
        "......KWGWK......",
        "......KWGgK......",
        "..KKKKWGGGgKKKK..",
        "KKWWWWGGGGGGGGgKK",
        ".KWGGGGGGGGGGGgK.",
        "..KWGGGGGGGGGgK..",
        "...KWGGGGGGGgK...",
        "....KWGGGGGgK....",
        "....KGGGGGGgK....",
        "...KGGGgggGGgK...",
        "...KGggKKKgggK...",
        "...KgKK...KKgK...",
        "...KK.......KK...",
    )
    /** 图鉴：放大镜 */
    val Dex = PxArt(
        ".....KKKKK........",
        "...KKFFFFFKK......",
        "..KFFVVVVVFuK.....",
        ".KFVVVVVVVVVuK....",
        ".KFVVVVVVVVVuK....",
        "KFVVVVVVVVVVVuK...",
        "KFVVVVVVVVVVVuK...",
        "KFVVVVVVVVVVVuK...",
        "KFVVVVVVVVVVVuK...",
        "KFVVVVVVVVVVVuK...",
        ".KFVVVVVVVVVuK....",
        ".KFVVVVVVVVVuK....",
        "..KuuVVVVVuuKbK...",
        "...KKuuuuuKKKLbK..",
        ".....KKKKK..KbLbK.",
        ".............KbLbK",
        "..............KbbK",
        "...............KKK",
    )
    /** 睡前陪伴：月亮和音符 */
    val Soothe = PxArt(
        ".....KKK......KKKKKK",
        "...KKwK.......KGGggK",
        "..KwwxK.......KGgKKK",
        ".KwvxK........KgK...",
        ".KwvxK........KgK...",
        "KwvvxK........KgK...",
        "KwvvxK........KgK...",
        "KwvvvwK.....KKGgK...",
        "KwvvvxK....KGGGgK...",
        "KwvvvvwK...KGGGgK...",
        "KxvvvvvxK..KgggK....",
        ".KvvvvvvxKKKKKKK....",
        ".KxvvvvvvvvxKKxK....",
        "..KxxvvvvvvvxxK.....",
        "...KKxxxxxxxKK......",
        ".....KKKKKKK........",
    )
    /** 相框里的小喇叭（开） */
    val Sound = PxArt(
        ".....KK.......",
        "....KmK...K...",
        "...KmmK....K..",
        "KKKKmmK.K..K..",
        "KmmmmmK..K..K.",
        "KmmmmmK..K..K.",
        "KmmmmnK..K..K.",
        "KmmmmnK..K..K.",
        "KKKKnnK.K..K..",
        "...KnnK....K..",
        "....KnK...K...",
        ".....KK.......",
    )
    /** 相框里的小喇叭（关） */
    val Mute = PxArt(
        ".....KK.......",
        "....KCK.......",
        "...KCCK..K...K",
        "KKKKCCK...K.K.",
        "KCCCCCK....K..",
        "KCCCCCK...K.K.",
        "KCCCCSK..K...K",
        "KCCCCSK.......",
        "KKKKSSK.......",
        "...KSSK.......",
        "....KSK.......",
        ".....KK.......",
    )
    /** 按钮里的加号 */
    val Plus = PxArt(
        "...KKK...",
        "...KKK...",
        "...KKK...",
        "KKKKKKKKK",
        "KKKKKKKKK",
        "KKKKKKKKK",
        "...KKK...",
        "...KKK...",
        "...KKK...",
    )
    /** 场景铭牌：地图上的定位点 */
    val Pin = PxArt(
        "..KKK..",
        ".KrrrK.",
        "KrCCrrK",
        "KrCCrrK",
        "KrrrrRK",
        ".KrrRK.",
        "..KRK..",
        "...K...",
    )
}

/** 彩色小图标：像素风用像素图（按原格数，不拉伸），其他三种风格用各自的整套图标（StyleArt.kt），大小按 size */
@Composable
internal fun PxOrIcon(art: PxArt, icon: StyleIcon, desc: String?, size: Dp, dark: Boolean = isSystemInDarkTheme()) {
    if (Md.kind == MdKind.PIXEL) PxIcon(art, desc) else StyleIconView(icon, desc, size, dark = dark)
}
