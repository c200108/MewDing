package com.mengding.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Todo
import com.mengding.app.logic.Time
import com.mengding.app.logic.Todos
import com.mengding.app.logic.tr
import com.mengding.app.notify.Notifier
import kotlinx.coroutines.delay
import java.util.UUID

private val TINTS = listOf(Color(0xFFDFF3E4), Color(0xFFFBF0AE), Color(0xFFD9EDF9), Color(0xFFFBDFE0))

/** 深色下浅色混进去全是灰的，用浓一点的同色 */
private val DEEP = listOf(Color(0xFF3FA06E), Color(0xFFC79A2A), Color(0xFF3F8CC4), Color(0xFFCC5F72))

/** 便签页里的「待办」：彩色卡片，点圆圈打勾，点文字改，左滑删除；做完的变灰沉底 */
@Composable
fun TodoList(todos: List<Todo>, swipe: SwipeState) {
    val ctx = LocalContext.current
    var edit by remember { mutableStateOf<Todo?>(null) }
    var askDelete by remember { mutableStateOf<Todo?>(null) }
    // 停在这页时，到点的自己变红
    var now by remember { mutableLongStateOf(Time.now()) }
    LaunchedEffect(todos) { while (true) { now = Time.now(); delay(60_000 - now % 60_000 + 50) } }
    val list = remember(todos) { Todos.sorted(todos) }
    // 颜色按加进来的先后轮着用，打勾、改字都不变
    val tint = remember(todos) { todos.sortedBy { it.createdAt }.withIndex().associate { (i, t) -> t.id to i % 4 } }
    val left = list.count { it.doneAt == 0L }
    val state = rememberLazyListState()
    LaunchedEffect(state.isScrollInProgress) { swipe.close() }
    val delColor = lerp(P.danger, Color.Black, .16f)
    Box(Modifier.fillMaxSize()) {
        if (list.isEmpty()) MdEmpty(tr("还没有待办，点右下角加一条"), Modifier.padding(top = 48.dp))
        LazyColumn(Modifier.fillMaxSize(), state) {
            if (list.isNotEmpty()) item(key = "head") {
                Text(if (left > 0) tr("{0} 条待办", left) else tr("都做完啦"), Modifier.padding(start = 4.dp, bottom = 8.dp), fontSize = 14.sp, color = P.sub)
            }
            items(list, key = { it.id }) { t ->
                Column(Modifier.animateItem()) {
                    SwipeRow(t.id, swipe, listOf(SwipeAction(tr("删除"), Ic.Trash, delColor) { askDelete = t })) {
                        TodoCard(t, tint[t.id] ?: 0, now, onTick = { if (swipe.openKey == t.id) swipe.close() else Todos.toggle(ctx, t.id) }) {
                            if (swipe.openKey == t.id) swipe.close() else edit = t
                        }
                    }
                    Gap(10.dp)
                }
            }
            item(key = "end") { Gap(90.dp) }
        }
        MdFab(Ic.Plus, tr("新建待办"), Modifier.align(Alignment.BottomEnd).padding(end = 4.dp, bottom = 20.dp)) {
            edit = Todo(UUID.randomUUID().toString(), createdAt = Time.now())
        }
    }
    edit?.let { t -> TodoDialog(t, isNew = todos.none { it.id == t.id }, onDismiss = { edit = null }) { Todos.save(ctx, it); edit = null } }
    askDelete?.let { t ->
        MdConfirm(tr("删除这条待办？"), t.text.take(40) + (if (t.text.length > 40) "…" else "") + "\n" + tr("删掉就找不回来了。"), tr("删除"), danger = true, onDismiss = { askDelete = null }) {
            Todos.delete(ctx, t.id); askDelete = null
        }
    }
}

@Composable
private fun TodoCard(t: Todo, tint: Int, now: Long, onTick: () -> Unit, onOpen: () -> Unit) {
    val done = t.doneAt > 0; val dark = isSystemInDarkTheme()
    val base = if (done) (if (dark) lerp(P.card, Color.Gray, .12f) else Color(0xFFEFEDEA)) else if (dark) lerp(P.card, DEEP[tint], .34f) else TINTS[tint]
    val gray = if (dark) Color(0xFF9A938E) else Color(0xFF7F7873)
    val ink = if (done) gray else P.ink
    val say = if (done) tr("已完成：{0}", t.text) else tr("未完成：{0}", t.text)
    Row(
        Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).mdPanel(mdShape(16.dp), base).clickable(onClickLabel = tr("修改"), onClick = onOpen).heightIn(min = 62.dp).padding(end = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // 圆圈 24，能点的范围 52
        Box(Modifier.size(width = 52.dp, height = 62.dp).toggleable(done, role = Role.Checkbox) { onTick() }.semantics { contentDescription = say }, contentAlignment = Alignment.Center) {
            Box(Modifier.size(24.dp).then(if (done) Modifier.background(gray, CircleShape) else Modifier.border(2.5.dp, P.ink, CircleShape)), contentAlignment = Alignment.Center) {
                if (done) MdIcon(Ic.Check, null, Modifier.size(16.dp), if (dark) Color(0xFF26221F) else Color.White)
            }
        }
        Column(Modifier.weight(1f).padding(vertical = 10.dp)) {
            Text(t.text, fontSize = 16.5.sp, lineHeight = 22.sp, fontWeight = FontWeight.Bold, color = ink, maxLines = 4, overflow = TextOverflow.Ellipsis,
                textDecoration = if (done) TextDecoration.LineThrough else null)
            Todos.whenText(t, now)?.let {
                Text(it, fontSize = 13.5.sp, lineHeight = 18.sp, color = if (done) gray else if (Todos.late(t, now)) (if (dark) Color(0xFFFF9A92) else Color(0xFFB93A34)) else P.sub)
            }
        }
    }
}

@Composable
private fun TodoDialog(todo: Todo, isNew: Boolean, onDismiss: () -> Unit, onSave: (Todo) -> Unit) {
    val ctx = LocalContext.current
    var t by remember(todo.id) { mutableStateOf(todo) }
    var pickDate by remember { mutableStateOf(false) }
    var pickTime by remember { mutableStateOf(false) }
    val at = Todos.at(t)
    // 新建时直接能打字
    val focus = remember { FocusRequester() }
    if (isNew) LaunchedEffect(Unit) { delay(150); runCatching { focus.requestFocus() } }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (isNew) tr("新建待办") else tr("修改待办")) },
        text = {
            Column {
                OutlinedTextField(t.text, { t = t.copy(text = it.replace('\n', ' ').take(Todos.MAX)) }, Modifier.fillMaxWidth().focusRequester(focus), placeholder = { Text(tr("要做什么？")) }, maxLines = 4)
                Gap(6.dp)
                ValueRow(tr("提醒时间"), Todos.whenText(t, Time.now()) ?: tr("不提醒")) { pickDate = true }
                if (at != null) {
                    val bad = remember { Notifier.ringProblem(ctx) }
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Text(
                            when { at <= Time.now() -> tr("这个时间已经过了，不会再提醒"); bad != null -> tr("现在响不了：{0}", bad); else -> tr("到点叮叮叮提醒一次") },
                            Modifier.weight(1f), fontSize = 12.sp, color = if (at <= Time.now() || bad != null) P.danger else P.sub,
                        )
                        if (bad != null && at > Time.now()) TextButton({ Notifier.fixRing(ctx) }) { Text(tr("去打开")) }
                        TextButton({ t = t.copy(date = null, time = null) }) { Text(tr("不提醒")) }
                    }
                }
            }
        },
        confirmButton = { TextButton({ if (t.text.isNotBlank()) onSave(t) }, enabled = t.text.isNotBlank()) { Text(if (isNew) tr("加上") else tr("保存")) } },
        dismissButton = { TextButton(onDismiss) { Text(tr("取消")) } },
    )
    if (pickDate) DateDialog({ pickDate = false }, initial = t.date ?: Time.today().toString(), title = tr("哪天提醒")) { d -> t = t.copy(date = d, time = t.time); pickDate = false; pickTime = true }
    // 选了日期没选时间就关掉：日期也不留，免得以为设好了
    if (pickTime) TimeDialog(t.time ?: Time.fmt(Time.dateTimeOf(Time.now() + 3_600_000).toLocalTime().withMinute(0)), tr("几点提醒"),
        { pickTime = false; if (t.time == null) t = t.copy(date = null) }) { h -> t = t.copy(time = h); pickTime = false }
}
