package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.BlockType
import com.mengding.app.data.Note
import com.mengding.app.data.NoteReminder
import com.mengding.app.data.Repeat
import com.mengding.app.data.Store
import com.mengding.app.data.TrashedNote
import com.mengding.app.logic.NoteMedia
import com.mengding.app.logic.NoteTrash
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import java.time.format.DateTimeFormatter
import java.util.UUID

/** 便签列表（需求：便签模块） */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun NotesScreen() {
    val ctx = LocalContext.current
    val state by Store.notes.collectAsState()
    var query by remember { mutableStateOf("") }
    var menuFor by remember { mutableStateOf<Note?>(null) }
    var askDelete by remember { mutableStateOf<Note?>(null) }
    val list = state.notes
        .filter { query.isBlank() || noteText(it).contains(query.trim(), ignoreCase = true) }
        .sortedWith(compareByDescending<Note> { it.pinned }.thenByDescending { it.updatedAt })

    val swipe = remember { SwipeState() }
    val listState = androidx.compose.foundation.lazy.rememberLazyListState()
    androidx.compose.runtime.LaunchedEffect(listState.isScrollInProgress, query) { swipe.close() }
    androidx.activity.compose.BackHandler(swipe.openKey != null) { swipe.close() }
    fun togglePin(n: Note) = Store.updateNotes { s -> s.copy(notes = s.notes.map { if (it.id == n.id) it.copy(pinned = !it.pinned) else it }) }
    // 按钮上是白字：底色压深一点才看得清
    val pinColor = androidx.compose.ui.graphics.lerp(P.blue, Color.Black, .34f); val delColor = androidx.compose.ui.graphics.lerp(P.danger, Color.Black, .16f)

    Box(Modifier.fillMaxSize().swipeCloseOutside(swipe)) {
        Column(Modifier.fillMaxSize().statusBarsPadding().navigationBarsPadding().padding(horizontal = 16.dp)) {
            Box(Modifier.offset(x = (-8).dp)) { MdTopBar(tr("便签"), if (Nav.stack.isNotEmpty()) ({ Nav.back() }) else null) }
            MdTabs(listOf("notes" to tr("便签"), "todo" to tr("待办")), if (Nav.todo) "todo" else "notes") { swipe.close(); Nav.todo = it == "todo" }
            Gap(10.dp)
            if (Nav.todo) { TodoList(state.todos, swipe); return@Column }
            Row(
                Modifier.fillMaxWidth().padding(end = 3.dp, bottom = 3.dp).mdPanel(mdShape(16.dp)).padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                MdIcon(Ic.Search, null, Modifier.size(18.dp), P.sub)
                Spacer(Modifier.width(8.dp))
                Box(Modifier.weight(1f)) {
                    if (query.isEmpty()) Text(tr("搜索便签"), color = P.sub, fontSize = 15.sp)
                    BasicTextField(query, { query = it }, Modifier.fillMaxWidth(), singleLine = true,
                        textStyle = TextStyle(fontSize = 15.sp, color = P.ink), cursorBrush = SolidColor(P.mint))
                }
            }
            Gap(10.dp)
            // 关心 TA：在「我的 → 提醒设置」里打开后才出现
            if (com.mengding.app.logic.Period.careEnabled(Store.config.collectAsState().value)) {
                CareEntry()
                Gap(10.dp)
            }
            if (list.isEmpty()) {
                MdEmpty(if (query.isBlank()) tr("还没有便签，点右下角写一条") else tr("没有找到"), Modifier.padding(top = 48.dp))
            }
            LazyColumn(Modifier.fillMaxSize(), listState) {
                items(list, key = { it.id }) { n ->
                    SwipeRow(n.id, swipe, listOf(
                        SwipeAction(if (n.pinned) tr("取消置顶") else tr("置顶"), Ic.Pin, pinColor) { togglePin(n) },
                        SwipeAction(tr("删除"), Ic.Trash, delColor) { askDelete = n },
                    )) {
                        // 左滑开着时，点卡片是收回
                        NoteCard(n, Modifier.combinedClickable(onClick = { if (swipe.openKey == n.id) swipe.close() else Nav.go("note:${n.id}") },
                            onLongClick = { swipe.close(); menuFor = n }))
                    }
                    Gap(10.dp)
                }
                if (state.trash.isNotEmpty()) item {
                    TextButton({ Nav.go("note_trash") }, Modifier.fillMaxWidth()) { Text(tr("回收站（{0}）", state.trash.size), color = P.sub) }
                }
                item { Gap(80.dp) }
            }
        }
        if (!Nav.todo) MdFab(Ic.Plus, tr("新建便签"), Modifier.align(Alignment.BottomEnd).navigationBarsPadding().padding(20.dp)) { Nav.go("note:new") }
    }

    askDelete?.let { n ->
        MdConfirm(tr("删除这条便签？"), tr("会先放进回收站，{0} 天内都能找回。", NoteTrash.KEEP_DAYS), tr("删除"), danger = true, onDismiss = { askDelete = null }) {
            deleteNote(n); Reminders.reschedule(ctx); askDelete = null
        }
    }
    menuFor?.let { n ->
        AlertDialog(
            onDismissRequest = { menuFor = null },
            title = { Text(n.title.ifBlank { tr("便签") }) },
            text = {
                Column {
                    Text(if (n.pinned) tr("取消置顶") else tr("置顶"), Modifier.fillMaxWidth().clickable {
                        togglePin(n); menuFor = null
                    }.padding(vertical = 12.dp), fontSize = 16.sp, color = P.ink)
                    Text(tr("删除"), Modifier.fillMaxWidth().clickable {
                        askDelete = n; menuFor = null
                    }.padding(vertical = 12.dp), fontSize = 16.sp, color = P.danger)
                }
            },
            confirmButton = { TextButton({ menuFor = null }) { Text(tr("取消")) } },
        )
    }
}

/** 删便签：先放进回收站 */
fun deleteNote(n: Note) = NoteTrash.moveIn(n)

/** 什么都没写的便签不留；刚放进回收站的那条，它的图片和视频不能动 */
fun discardBlank(id: String) {
    if (Store.notesNow.trash.none { it.note.id == id }) runCatching { com.mengding.app.logic.NoteVideo.files.deleteNote(id) }
    Store.updateNotes { s -> s.copy(notes = s.notes.filterNot { it.id == id }) }
}

/** 便签回收站 */
@Composable
fun NoteTrashPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val state by Store.notes.collectAsState()
    var purge by remember { mutableStateOf<List<TrashedNote>?>(null) }
    val list = state.trash.sortedByDescending { it.deletedAt }
    PageScaffold(tr("便签回收站")) {
        Text(tr("删掉的便签在这里留 {0} 天，之后连同图片、录音和视频一起彻底删除。", NoteTrash.KEEP_DAYS), fontSize = 13.sp, color = P.sub)
        Gap(10.dp)
        if (list.isEmpty()) MdEmpty(tr("回收站是空的"), Modifier.padding(top = 48.dp))
        list.forEach { t ->
            MCard(padding = 12.dp) {
                Text(t.note.title.ifBlank { noteText(t.note).trim().lineSequence().firstOrNull().orEmpty() }.ifBlank { tr("便签") },
                    fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(tr("还能留 {0} 天", NoteTrash.daysLeft(t, Time.now())), fontSize = 12.sp, color = P.sub)
                Gap(8.dp)
                HRow {
                    GhostButton(tr("放回便签"), Modifier.weight(1f)) {
                        NoteTrash.restore(t.note.id); Reminders.reschedule(ctx); toast(tr("已放回便签"))
                    }
                    GhostButton(tr("彻底删除"), Modifier.weight(1f)) { purge = listOf(t) }
                }
            }
            Gap(10.dp)
        }
        if (list.size > 1) TextButton({ purge = list }) { Text(tr("清空回收站"), color = P.danger) }
    }
    purge?.let { items ->
        MdConfirm(if (items.size == 1) tr("彻底删除这条便签？") else tr("清空回收站？"), tr("里面的图片、录音和视频也会一起删掉，不能再找回。"),
            tr("彻底删除"), danger = true, onDismiss = { purge = null }) { NoteTrash.purge(items); purge = null }
    }
}

fun noteText(n: Note): String = buildString {
    append(n.title).append('\n')
    n.blocks.forEach { b ->
        if (b.type == BlockType.TEXT) append(b.text).append('\n')
        if (b.type == BlockType.TABLE) b.table.forEach { r -> append(r.joinToString(" ")).append('\n') }
    }
}

@Composable
private fun NoteCard(n: Note, modifier: Modifier) {
    val preview = n.blocks.filter { it.type == BlockType.TEXT && it.text.isNotBlank() }.joinToString("  ") { it.text.replace('\n', ' ') }
    val images = n.blocks.count { it.type == BlockType.IMAGE }
    val audios = n.blocks.count { it.type == BlockType.AUDIO }
    val tables = n.blocks.count { it.type == BlockType.TABLE }
    val videos = n.blocks.count { it.type == BlockType.VIDEO }
    MdNoteCard(n.id, modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (n.pinned) { Icon(Ic.Pin, null, Modifier.size(16.dp), tint = P.pink); Spacer(Modifier.width(4.dp)) }
            Text(n.title.ifBlank { preview.take(20).ifBlank { tr("无标题") } }, Modifier.weight(1f), fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = P.ink, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(Time.dateTimeOf(n.updatedAt).format(DateTimeFormatter.ofPattern("M/d HH:mm")), fontSize = 12.sp, color = P.sub)
        }
        if (preview.isNotBlank()) {
            Gap(4.dp)
            Text(preview, fontSize = 14.sp, color = P.sub, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
        if (images + audios + tables + videos > 0 || n.reminder?.enabled == true) {
            Gap(8.dp)
            HRow(gap = 10.dp) {
                if (images > 0) Tag(Ic.Image, "$images")
                if (audios > 0) Tag(Ic.Music, "$audios")
                if (tables > 0) Tag(Ic.Table, "$tables")
                if (videos > 0) Tag(Ic.Video, "$videos")
                n.reminder?.takeIf { it.enabled }?.let { Tag(Ic.Bell, reminderLabel(it)) }
            }
        }
    }
}

@Composable
private fun Tag(icon: androidx.compose.ui.graphics.vector.ImageVector, text: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Icon(icon, null, Modifier.size(14.dp), tint = P.mintDeep)
        Spacer(Modifier.width(3.dp))
        Text(text, fontSize = 12.sp, color = P.mintDeep)
    }
}

fun reminderLabel(r: NoteReminder): String = when (r.repeat) {
    Repeat.ONCE -> (r.date?.let { runCatching { java.time.LocalDate.parse(it) }.getOrNull() }
        ?.let { "${it.monthValue}/${it.dayOfMonth} " } ?: "") + r.time
    Repeat.DATES -> tr("{0} 个日期 {1}", r.dates.size, r.time)
    else -> "${r.repeat.label} ${r.time}"
}

/** 新建便签时先建一个空的，退出时如果什么都没写就删掉 */
fun newNote(): Note {
    val now = Time.now()
    val n = Note(UUID.randomUUID().toString(), createdAt = now, updatedAt = now,
        blocks = listOf(com.mengding.app.data.Block(UUID.randomUUID().toString())))
    Store.updateNotes { it.copy(notes = it.notes + n) }
    return n
}

/** 便签页顶上固定的「关心 TA」入口：显示最近要来的那位，点进去管理 */
@Composable
private fun CareEntry() {
    val priv by Store.private.collectAsState()
    val soon = priv.care.mapNotNull { c -> com.mengding.app.logic.Period.careNext(c)?.let { c to it } }.minByOrNull { it.second }
    val inPeriod = priv.care.firstOrNull { com.mengding.app.logic.Period.careInPeriod(it) }
    Row(
        Modifier.fillMaxWidth().padding(end = 2.dp, bottom = 2.dp).mdBlock(P.pink).clickable { Nav.go("care") }
            .padding(horizontal = 14.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Ic.Heart, null, Modifier.size(22.dp), tint = P.pink)
        Spacer(Modifier.width(10.dp))
        Column(Modifier.weight(1f)) {
            Text(tr("关心 TA"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(
                when {
                    inPeriod != null -> tr("{0} 正在经期，多照顾 TA 一点", inPeriod.name)
                    soon != null -> tr("{0} 大约 {1} 天后", soon.first.name, com.mengding.app.logic.Period.daysUntil(soon.second))
                    else -> tr("帮伴侣、家人、朋友记经期，到时提醒你多照顾 TA")
                }, fontSize = 12.sp, color = P.sub, maxLines = 1,
            )
        }
        Icon(Ic.Next, null, Modifier.size(18.dp), tint = P.sub)
    }
}
