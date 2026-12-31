package com.mengding.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.VectorConverter
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.graphics.PathOperation
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.inset
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.compose.ui.zIndex
import com.mengding.app.AppLang
import com.mengding.app.data.Store
import com.mengding.app.logic.HomeWidgets
import com.mengding.app.logic.tr
import com.mengding.app.pet.SootheService
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlin.math.roundToInt

private fun widgetName(key: String) = tr(when (key) {
    "notes" -> "便签"; "room" -> "宠物部屋"; "reminders" -> "提醒设置"; "water" -> "喝水"; "games" -> "解压游戏"; "meal" -> "吃饭"
    "sleep" -> "睡觉"; "tasks" -> "今日小任务"; "mood" -> "今日心情"; "focus" -> "陪你专注"; "dex" -> "图鉴"; "period" -> "经期"; "farm" -> "农场"; else -> "睡前陪伴"
})

/** 组件的图标：和首页入口同一套底和画法 */
@Composable
private fun WidgetIcon(key: String) {
    if (key == "farm") {
        Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
            if (Md.kind == MdKind.PIXEL) Box(Modifier.size(pxCells(36)).pxShadow(1, 0.2f).drawBehind { drawPxFrame(PxFrames.panel, MdParchment) }, contentAlignment = Alignment.Center) { FarmIcon("wheat", "", 36.dp) }
            else StyleTile(StyleIcons.Dex, "", 0) { FarmIcon("wheat", "", it) }
        }
        return
    }
    fun art(px: PxArt, icon: StyleIcon, flavor: Int) = Triple(px, icon, flavor)
    val a = when (key) {
        "notes" -> art(PxArts.Notes, StyleIcons.Notes, 0); "games" -> art(PxArts.Games, StyleIcons.Games, 1)
        "room" -> art(PxArts.Room, StyleIcons.Room, 2); "reminders" -> art(PxArts.Remind, StyleIcons.Remind, 3)
        "water" -> art(PxArts.Water, StyleIcons.Water, 3); "meal" -> art(PxArts.Meal, StyleIcons.Meal, 2)
        "sleep" -> art(PxArts.Sleep, StyleIcons.Sleep, 0); "tasks" -> art(PxArts.Bell, StyleIcons.Bell, 0)
        "mood" -> art(PxArts.Mood, StyleIcons.Mood, 0); "focus" -> art(PxArts.Focus, StyleIcons.Focus, 3)
        "dex" -> art(PxArts.Dex, StyleIcons.Dex, 2); "period" -> art(PxArts.Period, StyleIcons.Period, 2)
        else -> art(PxArts.Soothe, StyleIcons.Soothe, 1)
    }
    Box(Modifier.size(54.dp), contentAlignment = Alignment.Center) {
        if (Md.kind == MdKind.PIXEL) PxTile(a.first, null) else StyleTile(a.second, "", a.third)
    }
}

private enum class Mark { MINUS, PLUS, DONE }

/** 右上角的小标记：减号收起、加号添加、对勾已经在首页 */
@Composable
private fun BadgeMark(m: Mark, modifier: Modifier = Modifier) {
    val k = Md.kind
    val face = when (m) { Mark.MINUS -> Color(0xFFE06A5A); Mark.PLUS -> LocalUiTheme.current.solid; Mark.DONE -> Color(0xFFA0959A) }
    val ink = when (k) { MdKind.LINE -> penInk(); MdKind.PIXEL -> MdWoodDark; else -> mdOutline() }
    Canvas(modifier.size(18.dp)) {
        val s = size.width; val u = s / 24
        val r = CornerRadius(when (k) { MdKind.COMIC -> s * .32f; MdKind.PIXEL -> 0f; else -> s / 2 })
        when (k) {
            MdKind.CREAM -> { drawRoundRect(lerp(face, Color.Black, .22f), Offset(0f, 1.7.dp.toPx()), size, r); drawRoundRect(face, cornerRadius = r) }
            MdKind.LINE -> { drawRoundRect(face, cornerRadius = r); drawRoundRect(ink, cornerRadius = r, style = Stroke(1.dp.toPx())) }
            MdKind.COMIC -> { drawRoundRect(ink, Offset(1.3.dp.toPx(), 1.7.dp.toPx()), size, r); drawRoundRect(face, cornerRadius = r); drawRoundRect(ink, cornerRadius = r, style = Stroke(2.dp.toPx())) }
            MdKind.PIXEL -> { drawRect(ink); val b = 1.3.dp.toPx(); drawRect(face, Offset(b, b), Size(s - 2 * b, s - 2 * b)); drawRect(Color.White.copy(alpha = .4f), Offset(b, b), Size(s - 2 * b, b)) }
        }
        val pen = Stroke(3.2f * u, cap = if (k == MdKind.PIXEL) StrokeCap.Butt else StrokeCap.Round, join = StrokeJoin.Round)
        drawPath(Path().apply {
            if (m == Mark.DONE) { moveTo(7 * u, 12.5f * u); lineTo(10.5f * u, 16 * u); lineTo(17.5f * u, 9 * u) }
            else { moveTo(7 * u, 12 * u); lineTo(17 * u, 12 * u); if (m == Mark.PLUS) { moveTo(12 * u, 7 * u); lineTo(12 * u, 17 * u) } }
        }, Color.White, style = pen)
    }
}

/** 一格：图标 + 名字；名字最多两行 */
@Composable
private fun WidgetCell(key: String, mark: Mark?, modifier: Modifier = Modifier, onMark: (() -> Unit)? = null) {
    val cfg by Store.config.collectAsState()
    val soothing by SootheService.playing.collectAsState()
    val busy = (key == "focus" && cfg.focus != null) || (key == "soothe" && soothing != null)
    Column(modifier.padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Box {
            WidgetIcon(key)
            if (mark != null) Box(Modifier.align(Alignment.TopEnd).offset(17.dp, (-17).dp).size(40.dp)
                .then(if (onMark != null) Modifier.clickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = tr("收起")) { onMark() } else Modifier),
                contentAlignment = Alignment.Center) { BadgeMark(mark) }
        }
        Gap(4.dp)
        // 正在专注、正在放声音：名字用亮色，读屏会说「进行中」
        CellName(widgetName(key), if (busy) Modifier.semantics { stateDescription = tr("进行中") } else Modifier, busy)
    }
}

/** 格子下面的名字：一行放得下就一行；放不下先缩到 0.85 倍；还不行就从中间断成两行，不会只掉一个字下去 */
@Composable
private fun CellName(name: String, modifier: Modifier = Modifier, bold: Boolean = false) {
    val m = rememberTextMeasurer(); val d = LocalDensity.current; val base = LocalTextStyle.current
    BoxWithConstraints(modifier) {
        val w = constraints.maxWidth
        val (text, size) = remember(name, w, d, base, bold) {
            fun fits(z: Float) = m.measure(name, base.copy(fontSize = z.sp, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal), softWrap = false, maxLines = 1, density = d).size.width <= w
            if (fits(12f)) name to 12f else if (fits(12f * .85f)) name to 12f * .85f
            else if (name.any { it == ' ' }) name to 12f else name.take(name.length / 2) + "\n" + name.drop(name.length / 2) to 12f
        }
        Text(text, fontSize = size.sp, lineHeight = 15.sp, color = if (bold) P.mintDeep else P.ink, fontWeight = if (bold) FontWeight.Bold else FontWeight.Normal,
            maxLines = 2, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

/** 英文名、大字号要两行，格子高一点 */
@Composable
private fun cellHeight(): Dp {
    val d = LocalDensity.current
    val lines = if (AppLang.current == AppLang.EN || d.fontScale > 1.15f) 2 else 1
    return 74.dp + with(d) { 15.sp.toDp() } * lines + (if (lines > 1) 8.dp else 0.dp)   // 大字号时系统把大数压得更小，所以按一行算再乘
}

private fun openPage(key: String) { if (key == "period") { Nav.stack.clear(); Nav.tab = "period" } else Nav.go(key) }

/** 没开经期功能的人看不到「经期」这一格；没用立体场景、场景里没有农场的看不到「农场」 */
private fun usable(st: com.mengding.app.data.ConfigState, key: String) = when (key) {
    "period" -> com.mengding.app.logic.Period.enabled(st)
    "farm" -> FarmUi.shown(st)
    else -> true
}

/**
 * 首页「我的组件」：小图标一行四个，最后一格是「添加组件」，下面是整张的卡片。
 * 「编辑」出减号，按住图标拖动换位置。card：画某一张卡片；loading：立体场景还在加载，提示先不出
 */
@Composable
fun HomeWidgetsSection(loading: Boolean = false, card: @Composable (String) -> Unit) {
    val cfg by Store.config.collectAsState()
    var edit by remember { mutableStateOf(false) }
    var library by remember { mutableStateOf(false) }
    var hint by rememberSaveable { mutableStateOf<String?>(null) }
    fun drop(k: String) = Store.update { it.copy(settings = HomeWidgets.toggle(it.settings, k)) }

    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        SectionTitle(tr("我的组件"), Modifier.weight(1f))
        Text(if (edit) tr("完成") else tr("编辑"), Modifier.padding(top = 8.dp).clip(RoundedCornerShape(10.dp)).clickable(role = Role.Button) { edit = !edit }.padding(horizontal = 10.dp, vertical = 8.dp),
            fontSize = 13.sp, color = P.mintDeep, fontWeight = if (edit) FontWeight.Bold else FontWeight.Normal)
    }
    TileGrid(HomeWidgets.tiles(cfg.settings).filter { usable(cfg, it) }, edit, onEdit = { edit = true }, onDrop = ::drop, onAdd = { hint = null; library = true })
    hint?.let { AddHint(it, HomeWidgets.tiles(cfg.settings).count { usable(cfg, it) } % 4) { hint = null } }
    HomeWidgets.cards(cfg.settings).forEach { k ->
        key(k) {
            Gap(10.dp)
            Box {
                card(k)
                if (edit) Box(Modifier.align(Alignment.TopEnd).offset(13.dp, (-13).dp).size(40.dp)
                    .clickable(remember { MutableInteractionSource() }, null, role = Role.Button) { drop(k) }
                    .semantics { contentDescription = tr("收起{0}", widgetName(k)) }, contentAlignment = Alignment.Center) { BadgeMark(Mark.MINUS) }
            }
        }
    }
    if (library) WidgetLibrary(card) { library = false }
    // 从老版本升上来：首页一下子少了东西，说一次去哪找。新装的不说
    val damage by Store.damage.collectAsState()
    val calm = cfg.settings.homeWidgets == null && damage == null && BadgeFx.queue.isEmpty() && cfg.styleShop?.notice != true && !ScenePackPanel.open &&
        cfg.seenVersion == com.mengding.app.BuildConfig.VERSION_NAME && Coach.page == null
    // 新手：首页那几条提示看完后，再说一句「添加组件」怎么用（只说一次）
    val fresh = cfg.settings.homeWidgets != null && Coach.page == null && BadgeFx.queue.isEmpty() && "home" in cfg.settings.tipsSeen && "home_widgets" !in cfg.settings.tipsSeen
    LaunchedEffect(calm, fresh, loading) {
        if (loading || !calm && !fresh) return@LaunchedEffect
        delay(1500)
        if (calm) hint = tr("其他功能收进「添加组件」里了") else if (hint == null) hint = tr("点「添加组件」能放更多功能，按住图标可以换位置")
        Store.update { st -> st.copy(settings = st.settings.copy(homeWidgets = st.settings.homeWidgets ?: HomeWidgets.DEFAULT, tipsSeen = (st.settings.tipsSeen + "home_widgets").distinct())) }
    }
}

/** 一句话贴在「添加组件」那格正下面，箭头指着它。占自己的一行，不盖住别的；点一下就收起。画法跟界面风格的卡片走 */
@Composable
private fun AddHint(text: String, col: Int, onClose: () -> Unit) {
    BoxWithConstraints(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
        val aim = maxWidth / 4 * (col + .5f); val w = minOf(maxWidth, 252.dp)
        val left = (aim - w * .75f).coerceIn(0.dp, maxWidth - w)
        Box(Modifier.offset(x = left).width(w).hintCard(aim - left)
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = tr("知道了")) { onClose() }
            .padding(start = 14.dp, end = 14.dp, top = 19.dp, bottom = 12.dp), contentAlignment = Alignment.Center) {
            Text(text.replace("，", "，\n"), fontSize = 14.sp, lineHeight = 19.sp, color = P.ink, textAlign = TextAlign.Center)
        }
    }
}

/** 提示卡片的底：上面 8dp 是小箭头，和卡片是同一块、同一圈描边。aim：箭头尖在哪 */
@Composable
private fun Modifier.hintCard(aim: Dp): Modifier {
    val k = Md.kind; val dark = isSystemInDarkTheme()
    val fill = mdSurface()
    val ink = when (k) { MdKind.CREAM -> if (dark) Color(0xFF8A7355) else Color(0xFFECD2A8); MdKind.LINE -> penHair(); else -> mdOutline() }
    val r = when (k) { MdKind.CREAM -> 18.dp; MdKind.COMIC -> 13.dp; else -> 14.dp }
    if (k == MdKind.PIXEL) return drawBehind {
        val c = pxCellOf(density).toFloat(); val rows = (8.dp.toPx() / c).toInt()
        translate(0f, rows * c) { inset(0f, 0f, 0f, rows * c) { drawPxFrame(PxFrames.panel, fill) } }
        // 箭头：一级一级的木头台阶，底下接进木框的上沿
        val x = (aim.toPx() / c).roundToInt() * c
        for (i in 0..rows) { drawRect(PxLine, Offset(x - (i + 1) * c, i * c), Size((i + 1) * 2 * c, c)); if (i > 0) drawRect(Color(0xFFA9713F), Offset(x - i * c, i * c), Size(i * 2 * c, c)) }
    }
    return drawBehind {
        val b = when (k) { MdKind.COMIC -> 2.4.dp; else -> 1.2.dp }.toPx()
        val t = 8.dp.toPx(); val a = 8.dp.toPx(); val low = when (k) { MdKind.LINE -> 0.dp; else -> 3.dp }.toPx()
        val box = androidx.compose.ui.geometry.Rect(b / 2, t, size.width - b / 2, size.height - b / 2 - low)
        val x = aim.toPx().coerceIn(r.toPx() + a, size.width - r.toPx() - a)
        val body = Path().apply {
            addRoundRect(androidx.compose.ui.geometry.RoundRect(box, CornerRadius(r.toPx())))
            val tip = Path().apply { moveTo(x - a, t + 1); quadraticTo(x - a * .25f, b / 2 + t * .3f, x, b / 2 + t * .1f); quadraticTo(x + a * .25f, b / 2 + t * .3f, x + a, t + 1); close() }
            op(this, tip, PathOperation.Union)
        }
        if (low > 0) translate(if (k == MdKind.COMIC) low * .7f else 0f, low) { drawPath(body, ink) }
        drawPath(body, fill)
        if (b > 0) drawPath(body, ink, style = Stroke(b, join = StrokeJoin.Round))
    }
}

@Composable
private fun TileGrid(saved: List<String>, edit: Boolean, onEdit: () -> Unit, onDrop: (String) -> Unit, onAdd: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    var order by remember { mutableStateOf(saved) }          // 拖的时候先在这里排，松手再存
    LaunchedEffect(saved) { order = saved }
    var dragging by remember { mutableStateOf<String?>(null) }
    var at by remember { mutableStateOf(Offset.Zero) }        // 正在拖的那格左上角
    val cellH = cellHeight()
    BoxWithConstraints(Modifier.fillMaxWidth().height(cellH * ((order.size + 4) / 4))) {
        val w = constraints.maxWidth / 4f; val h = with(LocalDensity.current) { cellH.toPx() }
        val cellW = maxWidth / 4
        fun slot(i: Int) = Offset(i % 4 * w, i / 4 * h)
        order.forEachIndexed { i, k ->
            key(k) {
                val home = slot(i)
                val pos = remember { Animatable(home, Offset.VectorConverter) }
                val held = dragging == k
                LaunchedEffect(home, held) { if (held) snapshotFlow { at }.collect { pos.snapTo(it) } else pos.animateTo(home, tween(180)) }
                val index by rememberUpdatedState(i)
                fun shift(by: Int) = Store.update { it.copy(settings = HomeWidgets.reorder(it.settings, HomeWidgets.move(order, k, index + by))) }
                Box(Modifier.offset { IntOffset(pos.value.x.roundToInt(), pos.value.y.roundToInt()) }.size(cellW, cellH).zIndex(if (held) 1f else 0f)
                    .graphicsLayer { val s = if (held) 1.08f else 1f; scaleX = s; scaleY = s }
                    .pointerInput(k, w, h) {
                        fun end() { if (dragging == k) { val now = order; dragging = null; Store.update { it.copy(settings = HomeWidgets.reorder(it.settings, now)) } } }
                        detectDragGesturesAfterLongPress(
                            onDragStart = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); at = slot(index); dragging = k; onEdit() },
                            onDragEnd = { end() }, onDragCancel = { end() },
                        ) { e, by ->
                            e.consume(); at += by
                            val to = ((at.y + h / 2) / h).toInt().coerceAtLeast(0) * 4 + ((at.x + w / 2) / w).toInt().coerceIn(0, 3)
                            val t = to.coerceIn(0, order.size - 1)
                            if (t != order.indexOf(k)) { order = HomeWidgets.move(order, k, t); haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                    }, contentAlignment = Alignment.TopCenter) {
                    WidgetCell(k, if (edit) Mark.MINUS else null, Modifier.width(78.dp)
                        .then(if (edit) Modifier else Modifier.clip(RoundedCornerShape(18.dp)).mdPressable(RoundedCornerShape(18.dp)) { openPage(k) })
                        .semantics(mergeDescendants = true) {
                            customActions = listOfNotNull(
                                if (index > 0) CustomAccessibilityAction(tr("往前挪")) { shift(-1); true } else null,
                                if (index < order.size - 1) CustomAccessibilityAction(tr("往后挪")) { shift(1); true } else null,
                                CustomAccessibilityAction(tr("收起")) { onDrop(k); true })
                        }, onMark = { onDrop(k) })
                }
            }
        }
        val last = slot(order.size)
        Box(Modifier.offset { IntOffset(last.x.roundToInt(), last.y.roundToInt()) }.size(cellW, cellH), contentAlignment = Alignment.TopCenter) { AddCell(onAdd) }
    }
}

/** 虚线框的「添加组件」 */
@Composable
private fun AddCell(onAdd: () -> Unit) {
    val k = Md.kind; val dark = isSystemInDarkTheme()
    val ink = when (k) { MdKind.CREAM -> if (dark) Color(0xFF8A7355) else Color(0xFFECD2A8); MdKind.LINE -> penInk().copy(alpha = .55f); MdKind.PIXEL -> if (dark) Color(0xFFC48B5C) else Color(0xFF8A5732); else -> mdOutline() }
    val plus = when (k) { MdKind.CREAM -> Color(0xFFC99A62); MdKind.LINE -> penInk(); else -> ink }
    Column(Modifier.width(78.dp).clip(RoundedCornerShape(18.dp)).mdPressable(RoundedCornerShape(18.dp), onClick = onAdd).padding(vertical = 6.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Canvas(Modifier.size(54.dp).padding(if (k == MdKind.LINE) 5.dp else 3.dp)) {
            val b = when (k) { MdKind.LINE -> 1.2.dp; MdKind.CREAM -> 1.7.dp; else -> 2.dp }.toPx()
            val r = CornerRadius(when (k) { MdKind.CREAM -> 15.dp; MdKind.LINE -> 11.dp; MdKind.COMIC -> 10.dp; else -> 0.dp }.toPx())
            val on = when (k) { MdKind.LINE -> 3.dp; else -> 5.dp }.toPx()
            drawRoundRect(ink, Offset(b / 2, b / 2), Size(size.width - b, size.height - b), r, Stroke(b, pathEffect = PathEffect.dashPathEffect(floatArrayOf(on, on * .8f))))
            val c = center; val l = 8.dp.toPx(); val t = (if (k == MdKind.LINE) 2.dp else 3.3.dp).toPx(); val cap = if (k == MdKind.PIXEL) StrokeCap.Butt else StrokeCap.Round
            drawLine(plus, c - Offset(l, 0f), c + Offset(l, 0f), t, cap); drawLine(plus, c - Offset(0f, l), c + Offset(0f, l), t, cap)
        }
        Gap(4.dp)
        CellName(tr("添加组件"))
    }
}

/** 从下面弹出的组件库：点一下添加 / 收起，按住直接打开（没放到首页也能用） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WidgetLibrary(card: @Composable (String) -> Unit, onClose: () -> Unit) {
    val cfg by Store.config.collectAsState()
    val on = HomeWidgets.shown(cfg.settings)
    val haptic = LocalHapticFeedback.current
    var peek by remember { mutableStateOf<String?>(null) }   // 整张卡片的没有单独一页，就在这里打开
    val scope = androidx.compose.runtime.rememberCoroutineScope()
    val outer = LocalDensity.current     // 弹层是另一个窗口，会丢掉「字体」里调的字号，带进去
    val up = remember { Animatable(1f) }
    fun close() { scope.launch { up.animateTo(1f, tween(180)); onClose() } }
    Dialog({ if (peek != null) peek = null else close() }, DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false)) {
        val root = LocalView.current
        androidx.compose.runtime.SideEffect {
            (root.parent as? DialogWindowProvider)?.window?.let { win ->
                val lp = win.attributes
                if (android.os.Build.VERSION.SDK_INT >= 30) lp.fitInsetsTypes = 0 else lp.flags = lp.flags or android.view.WindowManager.LayoutParams.FLAG_LAYOUT_IN_SCREEN
                win.attributes = lp
                win.setDimAmount(0f)
            }
        }
        LaunchedEffect(Unit) { up.animateTo(0f, tween(240)) }
        androidx.compose.runtime.CompositionLocalProvider(LocalDensity provides outer) {
        val dark = isSystemInDarkTheme()
        val maxH = (LocalConfiguration.current.screenHeightDp * .82f).dp
        Box(Modifier.fillMaxSize().drawBehind { drawRect(Color(0xFF2A1C1E), alpha = .5f * (1 - up.value)) }
            .clickable(remember { MutableInteractionSource() }, null, onClickLabel = tr("关闭")) { close() }, contentAlignment = Alignment.BottomCenter) {
            Column(Modifier.fillMaxWidth().graphicsLayer { translationY = up.value * size.height }
                .librarySheet(dark).clickable(remember { MutableInteractionSource() }, null) {}
                .heightIn(max = maxH).navigationBarsPadding(), horizontalAlignment = Alignment.CenterHorizontally) {
                MdGrabber()
                Row(Modifier.fillMaxWidth().padding(start = 22.dp, end = 22.dp, top = 12.dp, bottom = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(peek?.let { widgetName(it) } ?: tr("组件库"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    if (peek == null) Text(tr("点一下添加，再点一下收起；按住直接打开"), Modifier.weight(1f), fontSize = 12.sp, lineHeight = 15.sp, color = P.sub, textAlign = TextAlign.End)
                    else { Spacer(Modifier.weight(1f)); Text(tr("返回"), Modifier.clip(RoundedCornerShape(10.dp)).clickable { peek = null }.padding(horizontal = 10.dp, vertical = 8.dp), fontSize = 13.sp, color = P.mintDeep, fontWeight = FontWeight.Bold) }
                }
                Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(horizontal = 16.dp).padding(bottom = 20.dp)) {
                    peek?.let { card(it); return@Column }
                    fun open(k: String) { if (k in HomeWidgets.CARDS) peek = k else { onClose(); openPage(k) } }
                    HomeWidgets.ALL.filter { usable(cfg, it) }.chunked(4).forEach { row ->
                        Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                            row.forEach { k ->
                                val has = k in on
                                Box(Modifier.weight(1f), contentAlignment = Alignment.TopCenter) {
                                    WidgetCell(k, if (has) Mark.DONE else Mark.PLUS, Modifier.width(78.dp).clip(RoundedCornerShape(18.dp))
                                        .combinedClickable(remember { MutableInteractionSource() }, null, role = Role.Button, onClickLabel = if (has) tr("收起") else tr("添加"), onLongClickLabel = tr("打开"),
                                            onLongClick = { haptic.performHapticFeedback(HapticFeedbackType.LongPress); open(k) }) {
                                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                            Store.update { it.copy(settings = HomeWidgets.toggle(it.settings, k)) }
                                        }
                                        .semantics(mergeDescendants = true) { stateDescription = if (has) tr("已在首页") else tr("没放在首页") })
                                }
                            }
                            repeat(4 - row.size) { Spacer(Modifier.weight(1f)) }
                        }
                    }
                }
            }
            MdToastHost()
        }
        }
    }
}

/** 弹层的底：页面底色，四种风格各自的上沿 */
@Composable
private fun Modifier.librarySheet(dark: Boolean): Modifier {
    val k = Md.kind; val bg = P.cream
    val r = when (k) { MdKind.CREAM -> 23.dp; MdKind.LINE -> 16.dp; MdKind.COMIC -> 17.dp; MdKind.PIXEL -> 0.dp }
    val ink = when (k) { MdKind.LINE -> penInk(); MdKind.PIXEL -> MdWoodDark; MdKind.CREAM -> if (dark) Color(0xFF8A7355) else Color(0xFFECD2A8); else -> mdOutline() }
    val top = when (k) { MdKind.CREAM -> 2.7.dp; MdKind.LINE -> 1.3.dp; MdKind.COMIC -> 3.dp; MdKind.PIXEL -> 8.dp }
    return this.drawBehind {
        val t = top.toPx(); val rr = r.toPx()
        // 上沿一条边：比底大一圈的同一形状垫在后面，下面伸出屏幕看不见
        if (k == MdKind.PIXEL) { val b = 2.dp.toPx(); drawRect(ink); drawRect(Color(0xFFA9713F), Offset(0f, b), Size(size.width, t - 2 * b)) }
        else drawRoundRect(ink, Offset.Zero, Size(size.width, size.height + rr), CornerRadius(rr))
        val side = if (k == MdKind.LINE || k == MdKind.COMIC) t else 0f
        drawRoundRect(bg, Offset(side, t), Size(size.width - 2 * side, size.height + rr), CornerRadius((rr - t).coerceAtLeast(0f)))
    }.padding(top = top)
}
