package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.ExperimentalMaterial3Api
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.CustomReminder
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Customs
import com.mengding.app.logic.Time
import java.time.Instant
import java.time.ZoneOffset
import java.util.UUID

/** 一条自定义提醒的时间说明：「08:30、20:30 · 每天」「09:00–18:00 每 60 分钟 · 工作日」 */
fun customSummary(r: CustomReminder): String {
    val time = if (r.mode == "interval") tr("{0}–{1} 每 {2} 分钟", r.from, r.to, r.everyMin) else r.times.sorted().joinToString(tr("、"))
    val rep = when (r.repeat) {
        "workdays" -> tr("工作日")
        "weekdays" -> tr("每周") + r.weekdays.sorted().joinToString("") { WEEK[it - 1] }
        else -> tr("每天")
    }
    return "$time · $rep" + (r.endDate?.let { tr(" · 到 {0}", it) } ?: "")
}

private val WEEK = listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日"))

/** 我的 → 提醒设置 → 自定义提醒：列表 + 从模板新建 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun CustomRemindersPage() {
    val ctx = LocalContext.current
    val priv by Store.private.collectAsState()
    PageScaffold(tr("自定义提醒")) {
        Text(tr("吃药、久坐、护眼、护肤……想让宠物提醒什么都行。到点和喝水吃饭一样弹提醒，点「完成了」+2 萌点（和喝水吃饭共用每天 30 的上限）。"),
            fontSize = 13.sp, color = P.sub)
        Gap(10.dp)
        if (priv.customs.isNotEmpty()) MCard(padding = 12.dp) {
            priv.customs.forEachIndexed { i, r ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().clickable { Nav.go("custom:${r.id}") }.padding(vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically) {
                    CustomIcon(r.icon, r.enabled)
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(r.name, fontSize = 15.sp, color = if (r.enabled) P.ink else P.sub)
                        Text(customSummary(r), fontSize = 12.sp, color = P.sub)
                    }
                    MdSwitch(r.enabled, { v -> Actions.saveCustom(ctx, r.copy(enabled = v)) })
                }
            }
        }
        if (priv.customs.isNotEmpty()) {
            Gap(10.dp)
            MCard(padding = 12.dp) { NavRow(Ic.Calendar, tr("完成记录"), tr("按月看哪天做了、哪天跳过")) { Nav.go("customlog:${priv.customs.first().id}") } }
        }
        SectionTitle(tr("新建"))
        FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Customs.templates.forEachIndexed { i, t -> Pill(t.name, false) { Nav.go("custom:new$i") } }
            Pill(tr("自己建一个"), true) { Nav.go("custom:new") }
        }
    }
}

@Composable
fun CustomIcon(key: String, on: Boolean = true, size: androidx.compose.ui.unit.Dp = 40.dp) {
    // 带光影的彩色小图，自己就是完整的一张，后面不再垫色块；关掉的提醒淡一些
    androidx.compose.foundation.Image(androidx.compose.ui.res.painterResource(when (key) {
        "pill" -> com.mengding.app.R.drawable.remind_pill
        "stretch" -> com.mengding.app.R.drawable.remind_stretch
        "eye" -> com.mengding.app.R.drawable.remind_eye
        "skin" -> com.mengding.app.R.drawable.remind_skin
        else -> com.mengding.app.R.drawable.remind_bell
    }), null, Modifier.size(size), alpha = if (on) 1f else .45f)
}

private fun iconName(key: String) = when (key) {
    "pill" -> tr("吃药"); "stretch" -> tr("活动"); "eye" -> tr("护眼"); "skin" -> tr("护肤"); else -> tr("其他")
}

/** 编辑一条自定义提醒。arg：已有的 id，或 new（空白）/ new0..3（模板） */
@OptIn(ExperimentalLayoutApi::class, ExperimentalMaterial3Api::class)
@Composable
fun CustomEditPage(arg: String) {
    val ctx = LocalContext.current
    val toast = toaster()
    val isNew = arg.startsWith("new")
    val initial = remember(arg) {
        val id = UUID.randomUUID().toString()
        when {
            arg == "new" -> CustomReminder(id, "")
            isNew -> Customs.templates.getOrNull(arg.removePrefix("new").toIntOrNull() ?: -1)?.make?.invoke(id) ?: CustomReminder(id, "")
            else -> Store.priv.customs.firstOrNull { it.id == arg }
        }
    }
    if (initial == null) { androidx.compose.runtime.LaunchedEffect(Unit) { Nav.back() }; return }
    var r by remember(arg) { mutableStateOf(initial) }
    var addTime by remember { mutableStateOf(false) }
    var pickEnd by remember { mutableStateOf(false) }
    var confirmDelete by remember { mutableStateOf(false) }
    PageScaffold(if (isNew) tr("新建提醒") else tr("编辑提醒")) {
        MCard(padding = 12.dp) {
            OutlinedTextField(r.name, { r = r.copy(name = it.take(12)) }, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text(tr("名字（如：吃药）")) })
            Gap(10.dp)
            Text(tr("小图标"), fontSize = 14.sp, color = P.ink)
            Gap(6.dp)
            Row(Modifier.fillMaxWidth()) {
                Customs.icons.forEach { k ->
                    val on = r.icon == k
                    Column(Modifier.weight(1f).clip(mdShape(12.dp)).border(2.dp, if (on) P.mint else Color.Transparent, mdShape(12.dp))
                        .selectable(on, role = androidx.compose.ui.semantics.Role.RadioButton) { r = r.copy(icon = k) }.padding(vertical = 6.dp),
                        horizontalAlignment = Alignment.CenterHorizontally) {
                        CustomIcon(k, size = 44.dp)
                        Text(iconName(k), fontSize = 12.sp, lineHeight = 16.sp, color = if (on) P.ink else P.sub,
                            maxLines = 2, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    }
                }
            }
        }
        SectionTitle(tr("时间"))
        MCard(padding = 12.dp) {
            HRow {
                Pill(tr("几个固定时刻"), r.mode != "interval") { r = r.copy(mode = "fixed") }
                Pill(tr("每隔一段时间"), r.mode == "interval") { r = r.copy(mode = "interval") }
            }
            Gap(8.dp)
            if (r.mode == "interval") {
                StepperRow(tr("每隔"), r.everyMin, 15, 15, 240, tr("分钟")) { v -> r = r.copy(everyMin = v) }
                TimeRow(tr("从"), r.from) { t -> r = r.copy(from = t) }
                TimeRow(tr("到"), r.to) { t -> r = r.copy(to = t) }
                Text(tr("这个时段里每隔 {0} 分钟提醒一次，共 {1} 次；勿扰时段里不响。", r.everyMin, Customs.slots(r).size),
                    fontSize = 12.sp, color = P.sub)
            } else {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    r.times.sorted().forEach { t ->
                        Pill("$t  ×", true) { if (r.times.size > 1) r = r.copy(times = r.times - t) else toast(tr("至少留一个时刻")) }
                    }
                    Pill(tr("+ 加一个时刻"), false) { addTime = true }
                }
                Text(tr("点时刻上的 × 删掉。每个时刻完成一次就不再响。"), Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)
            }
        }
        SectionTitle(tr("重复"))
        MCard(padding = 12.dp) {
            HRow {
                listOf("daily" to tr("每天"), "workdays" to tr("工作日"), "weekdays" to tr("自选周几")).forEach { (k, v) ->
                    Pill(v, r.repeat == k) { r = r.copy(repeat = k, weekdays = if (k == "weekdays" && r.weekdays.isEmpty()) listOf(1, 3, 5) else r.weekdays) }
                }
            }
            if (r.repeat == "weekdays") {
                Gap(8.dp)
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    (1..7).forEach { d ->
                        val on = d in r.weekdays
                        Box(Modifier.size(38.dp).mdTile(on, radius = 19.dp)
                            .clickable { r = r.copy(weekdays = if (on) r.weekdays - d else r.weekdays + d) }, contentAlignment = Alignment.Center) {
                            Text(WEEK[d - 1], color = if (on) P.mintDeep else P.sub, fontSize = 14.sp, fontWeight = if (on) FontWeight.Bold else FontWeight.Normal)
                        }
                    }
                }
            }
            Gap(6.dp)
            ValueRow(tr("结束日期"), r.endDate ?: tr("不结束")) { pickEnd = true }
            ToggleRow(tr("开启这条提醒"), checked = r.enabled) { v -> r = r.copy(enabled = v) }
        }
        Gap(16.dp)
        PrimaryButton(tr("保存"), Modifier.fillMaxWidth()) {
            when {
                r.name.isBlank() -> toast(tr("给提醒起个名字吧"))
                r.repeat == "weekdays" && r.weekdays.isEmpty() -> toast(tr("至少选一天"))
                else -> { Actions.saveCustom(ctx, r.copy(name = r.name.trim())); toast(tr("保存好了")); Nav.back() }
            }
        }
        if (!isNew) {
            Gap(8.dp)
            GhostButton(tr("删除这条提醒"), Modifier.fillMaxWidth(), icon = Ic.Trash) { confirmDelete = true }
        }
    }
    if (addTime) TimeDialog("12:00", tr("加一个时刻"), { addTime = false }) { t -> addTime = false; if (t !in r.times) r = r.copy(times = r.times + t) }
    if (pickEnd) DateDialog({ pickEnd = false }, initial = r.endDate, title = tr("结束日期"),
        extra = tr("不结束") to { r = r.copy(endDate = null); pickEnd = false }) { d -> r = r.copy(endDate = d); pickEnd = false }
    if (confirmDelete) AlertDialog(
        onDismissRequest = { confirmDelete = false },
        title = { Text(tr("删除「{0}」？", r.name)) },
        text = { Text(tr("这条提醒和它的完成记录都会删掉。")) },
        confirmButton = { TextButton({ Actions.deleteCustom(ctx, r.id); confirmDelete = false; Nav.back() }) { Text(tr("删除"), color = P.pink) } },
        dismissButton = { TextButton({ confirmDelete = false }) { Text(tr("取消")) } },
    )
}

/**
 * 首页吃饭卡下面的「今天的其他提醒」：今天还没做完的自定义提醒，可以提前打勾；间隔型只显示今天完成几次。没有就整张不显示。
 */
@Composable
fun OtherRemindersCard() {
    val ctx = LocalContext.current
    val toast = toaster()
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val list = remember(priv, today) { Customs.todayList(priv, today) }
    if (list.isEmpty()) return
    Gap(10.dp)
    MCard(padding = 14.dp) {
        Text(tr("今天的其他提醒"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
        list.forEach { r ->
            Row(Modifier.fillMaxWidth().padding(top = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                CustomIcon(r.icon, size = 36.dp)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(r.name, fontSize = 15.sp, color = P.ink)
                    val sub = if (r.mode == "interval") tr("今天完成 {0} 次 · 每 {1} 分钟", Customs.doneCount(priv, r.id, today), r.everyMin)
                        else tr("还没打勾：") + Customs.pending(r, priv, today).joinToString(tr("、")) { Time.fmt(it) }
                    Text(sub, fontSize = 12.sp, color = P.sub)
                }
                Box(Modifier.size(34.dp).mdTile(radius = 17.dp).clickable { toast(Actions.customDone(ctx, r.id)) },
                    contentAlignment = Alignment.Center) {
                    MdIcon(if (r.mode == "interval") Ic.Plus else Ic.Check, if (r.mode == "interval") tr("完成一次") else tr("提前打勾"),
                        Modifier.size(20.dp), P.mintDeep)
                }
            }
        }
    }
}
