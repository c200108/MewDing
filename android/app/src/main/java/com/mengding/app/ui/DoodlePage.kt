package com.mengding.app.ui

import android.graphics.Bitmap
import android.graphics.Paint
import android.graphics.Path
import android.graphics.PorterDuff
import android.graphics.PorterDuffXfermode
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.input.pointer.changedToUp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.Doodle
import com.mengding.app.logic.DoodleStroke
import com.mengding.app.logic.NoteMedia
import com.mengding.app.logic.tr
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 把一笔一笔画到位图上。底色不画进去（换板子颜色、用橡皮都只动笔画），存图时再垫 */
class DoodlePainter(val w: Int) {
    val h = (w / Doodle.RATIO).toInt()
    val bmp: Bitmap = Bitmap.createBitmap(w, h, Bitmap.Config.ARGB_8888)
    private val canvas = android.graphics.Canvas(bmp)
    private val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.STROKE; strokeCap = Paint.Cap.ROUND; strokeJoin = Paint.Join.ROUND }
    private val clear = PorterDuffXfermode(PorterDuff.Mode.CLEAR)
    private val path = Path()

    private fun use(s: DoodleStroke) { paint.color = s.color; paint.strokeWidth = s.width * w; paint.xfermode = if (s.erase) clear else null }

    /** 补上第 from 个点之后的部分。转折处用曲线带过去，慢慢画、快快划都是圆顺的 */
    fun extend(s: DoodleStroke, from: Int) {
        use(s)
        if (from == 0) canvas.drawPoint(s.x(0) * w, s.y(0) * w, paint)
        for (i in maxOf(1, from) until s.n) {
            val a = i - 1
            val x0 = if (a == 0) s.x(0) else (s.x(a - 1) + s.x(a)) / 2; val y0 = if (a == 0) s.y(0) else (s.y(a - 1) + s.y(a)) / 2
            path.rewind(); path.moveTo(x0 * w, y0 * w)
            path.quadTo(s.x(a) * w, s.y(a) * w, (s.x(a) + s.x(i)) / 2 * w, (s.y(a) + s.y(i)) / 2 * w)
            canvas.drawPath(path, paint)
        }
    }

    /** 抬手：从最后一个中点接到手指离开的地方 */
    fun finish(s: DoodleStroke) {
        if (s.n < 2) return
        use(s); val i = s.n - 1
        canvas.drawLine((s.x(i - 1) + s.x(i)) / 2 * w, (s.y(i - 1) + s.y(i)) / 2 * w, s.x(i) * w, s.y(i) * w, paint)
    }

    fun redraw(d: Doodle) { bmp.eraseColor(0); d.list.forEach { extend(it, 0); finish(it) } }

    companion object {
        /** 存进便签的图：宽 1080，垫上板子颜色 */
        fun export(d: Doodle): Bitmap {
            val p = DoodlePainter(1080); p.redraw(d)
            return Bitmap.createBitmap(p.w, p.h, Bitmap.Config.ARGB_8888).also { o ->
                android.graphics.Canvas(o).apply { drawColor(d.board); drawBitmap(p.bmp, 0f, 0f, null) }; o.setHasAlpha(false); p.bmp.recycle()
            }
        }
    }
}

/** 正在画的这张：转屏、切深色时页面会重建，画到一半的不能丢 */
object DoodleDraft {
    var d: Doodle? = null; private var note = ""
    fun of(id: String): Doodle = d?.takeIf { note == id } ?: Doodle().also { d = it; note = id }
}

/** 便签涂鸦板：盖在编辑页上面。画完存成图片，onDone 给文件名 */
@OptIn(androidx.compose.ui.ExperimentalComposeUiApi::class)
@Composable
fun DoodlePage(noteId: String, onClose: () -> Unit, onDone: (String) -> Unit) {
    val d = remember { DoodleDraft.of(noteId) }
    val toast = toaster(); val scope = rememberCoroutineScope()
    var rev by remember { mutableIntStateOf(0) }      // 画面变了
    var board by remember { mutableIntStateOf(d.board) }
    var pen by remember { mutableIntStateOf(Doodle.penFor(d.board, Doodle.PENS[0])) }
    var width by remember { mutableIntStateOf(1) }
    var erase by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    fun close() { DoodleDraft.d = null; onClose() }
    fun back() { if (saving) return; if (d.empty) close() else ask = true }
    BackHandler { back() }
    Column(Modifier.fillMaxSize().background(P.cream).pointerInput(Unit) { awaitPointerEventScope { while (true) awaitPointerEvent() } }
        .statusBarsPadding().navigationBarsPadding()) {
        var painter by remember { mutableStateOf<DoodlePainter?>(null) }
        fun step(f: () -> Unit) { f(); painter?.redraw(d); rev++ }
        val can = rev.let { d.canUndo to d.canRedo }; val blank = rev.let { d.empty }
        MdTopBar(tr("涂鸦"), { back() }) {
            MdTopIcon(Ic.Undo, tr("撤销"), if (can.first) P.ink else P.line) { step { d.undo() } }
            MdTopIcon(Ic.Redo, tr("重做"), if (can.second) P.ink else P.line) { step { d.redo() } }
            MdTopIcon(Ic.Trash, tr("清空"), if (blank) P.line else P.ink) { step { d.clear() } }
            TextButton({
                if (saving) return@TextButton
                if (blank) { toast(tr("还没画东西")); return@TextButton }
                saving = true
                scope.launch {
                    val name = withContext(Dispatchers.IO) { runCatching { DoodlePainter.export(d) }.getOrNull()?.let { b -> NoteMedia.savePng(b).also { b.recycle() } } }
                    saving = false
                    if (name == null) toast(tr("没存上，清理一下手机存储再试")) else { DoodleDraft.d = null; onDone(name) }
                }
            }) { Text(tr("完成"), fontSize = 16.sp, color = P.mintDeep) }
        }
        BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 14.dp, vertical = 6.dp), contentAlignment = Alignment.Center) {
            val w = minOf(maxWidth, maxHeight * Doodle.RATIO)
            val px = with(androidx.compose.ui.platform.LocalDensity.current) { w.roundToPx() }.coerceIn(1, 1600)
            val p = remember(px) { DoodlePainter(px).also { it.redraw(d) } }
            DisposableEffect(p) { painter = p; onDispose { if (painter === p) painter = null } }
            val img = remember(p) { p.bmp.asImageBitmap() }
            Canvas(Modifier.size(w, w / Doodle.RATIO).clip(RoundedCornerShape(14.dp)).background(Color(board)).border(1.5.dp, mdOutline(), RoundedCornerShape(14.dp))
                .semantics { contentDescription = tr("画板，用手指在上面画") }
                .pointerInput(p) {
                    awaitEachGesture {
                        val first = awaitFirstDown(requireUnconsumed = false); first.consume()
                        val s = DoodleStroke(pen, Doodle.WIDTHS[width] * if (erase) 2f else 1f, erase); val k = size.width.toFloat()
                        s.add(first.position.x / k, first.position.y / k); p.extend(s, 0); rev++
                        try {
                            while (true) {
                                val e = awaitPointerEvent(); val c = e.changes.firstOrNull { it.id == first.id } ?: break
                                val from = s.n
                                c.historical.forEach { s.add(it.position.x / k, it.position.y / k) }
                                s.add(c.position.x / k, c.position.y / k)
                                e.changes.forEach { it.consume() }
                                if (s.n > from) { p.extend(s, from); rev++ }
                                if (c.changedToUp() || !c.pressed) break
                            }
                        } finally { p.finish(s); d.add(s); rev++ }   // 中途被系统打断，画好的也留着
                    }
                }) { rev; drawImage(img) }
        }
        Column(Modifier.fillMaxWidth().background(mdSurface()).padding(vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            ToolRow(tr("笔")) {
                Dot(Color(pen), erase, tr("橡皮"), icon = Ic.Eraser) { erase = !erase }
                Doodle.PENS.forEach { c -> Dot(Color(c), !erase && pen == c, tr("笔色")) { pen = c; erase = false } }
            }
            ToolRow(tr("粗细")) {
                Doodle.WIDTHS.forEachIndexed { i, _ -> Dot(if (width == i) P.mintDeep else P.sub, width == i, tr("粗细 {0}", i + 1), dot = 5 + i * 4) { width = i } }
            }
            ToolRow(tr("板子")) {
                Doodle.BOARDS.forEach { c -> Dot(Color(c), board == c, tr("板子颜色")) { board = c; d.board = c; pen = Doodle.penFor(c, pen) } }
            }
        }
    }
    if (ask) AlertDialog(
        onDismissRequest = { ask = false },
        title = { Text(tr("这张不要了？")) },
        text = { Text(tr("画好的还没放进便签。")) },
        confirmButton = { TextButton({ ask = false; close() }) { Text(tr("不要了"), color = P.danger) } },
        dismissButton = { TextButton({ ask = false }) { Text(tr("接着画")) } },
    )
}

@Composable
private fun ToolRow(name: String, content: @Composable () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(name, Modifier.width(44.dp), fontSize = 13.sp, color = P.sub, maxLines = 1)
        Row(Modifier.weight(1f).horizontalScroll(rememberScrollState()), verticalAlignment = Alignment.CenterVertically) { content(); Spacer(Modifier.width(14.dp)) }
    }
}

@Composable
private fun Dot(color: Color, on: Boolean, say: String, dot: Int = 26, icon: androidx.compose.ui.graphics.vector.ImageVector? = null, onClick: () -> Unit) {
    Box(Modifier.size(40.dp).clip(CircleShape).border(2.5.dp, if (on) P.mint else Color.Transparent, CircleShape)
        .clickable(onClick = onClick).semantics { contentDescription = say; this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on },
        contentAlignment = Alignment.Center) {
        if (icon != null) MdIcon(icon, null, Modifier.size(24.dp), if (on) P.mintDeep else P.ink)
        else Box(Modifier.size(dot.dp).clip(CircleShape).background(color).border(1.dp, P.line, CircleShape))
    }
}
