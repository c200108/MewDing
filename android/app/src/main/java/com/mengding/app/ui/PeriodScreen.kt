package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.CarePerson
import com.mengding.app.data.DayNote
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Economy
import com.mengding.app.logic.Period
import com.mengding.app.logic.PeriodLog
import com.mengding.app.logic.PeriodReport
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

@Composable
fun PeriodScreen() {
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("经期"), actions = { MdTopIcon(Ic.Gear, tr("经期设置"), P.mintDeep) { Nav.go("period_set") } }) {
        MyPeriod(cfg.settings.ovulationShown)
        Gap()
        MCard(padding = 12.dp) {
            NavRow(Ic.Chart, tr("看统计"), tr("最近 12 次周期、体温曲线")) { Nav.go("period_stats") }
            Divider()
            NavRow(Ic.Note, tr("给医生看的记录"), tr("把最近几个月的记录做成 PDF")) { Nav.go("period_doctor") }
        }
        Gap(10.dp)
        Text(tr("想帮伴侣、家人或朋友记经期，可以用「我的」里的「关心 TA」。"), fontSize = 12.sp, color = P.sub)
        Gap()
        Text(tr("预测根据你的记录推算，仅供参考，不能用于避孕或医疗判断。"), fontSize = 12.sp, color = P.sub)
    }
}

@Composable
private fun MyPeriod(showOvulation: Boolean) {
    val ctx = LocalContext.current
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val f = remember(priv, today) { PeriodLog.forecast(priv, today) }
    val coming = remember(priv, today) { PeriodLog.coming(priv, today) }
    var monthKey by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf(YearMonth.now(Time.zone()).toString()) }
    val month = YearMonth.parse(monthKey)
    var day by remember { mutableStateOf<LocalDate?>(null) }
    /** 刚标上的那天：是第一天的话，日历下面问要不要补齐 */
    var fresh by androidx.compose.runtime.saveable.rememberSaveable { mutableStateOf<String?>(null) }

    MCard {
        val paused = !PeriodLog.active(priv)
        val last = PeriodLog.lastStart(priv, today)
        val n = PeriodLog.cycleDay(priv, today)
        Text(
            when {
                priv.periodState == PeriodLog.PREGNANT -> tr("孕期中，已暂停预测")
                paused -> tr("调理中，已暂停预测")
                f.current != null -> tr("经期第 {0} 天", java.time.temporal.ChronoUnit.DAYS.between(f.current.start, today) + 1)
                n != null -> tr("周期第 {0} 天", n)
                last == null -> tr("还没有记录")
                else -> tr("很久没记了")
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = P.ink,
        )
        Gap(4.dp)
        if (f.nextStart != null) {
            val left = Period.daysUntil(f.nextStart, today) ?: 0
            Text(if (left > 0) tr("距下次约 {0} 天 · 预计 {1} 月 {2} 日", left, f.nextStart.monthValue, f.nextStart.dayOfMonth)
                else tr("预计 {0} 月 {1} 日，就这几天", f.nextStart.monthValue, f.nextStart.dayOfMonth), fontSize = 14.sp, color = P.ink)
        }
        if (last != null) Text(tr("末次月经 {0} 月 {1} 日", last.monthValue, last.dayOfMonth), fontSize = 13.sp, color = P.sub)
        else if (!paused) Text(tr("在下面的日历上点一下经期开始的那天，标记为经期。"), fontSize = 13.sp, color = P.sub)
        if (f.nextStart != null) Text(f.confidence, fontSize = 12.sp, color = P.sub)
        if (showOvulation && f.ovulation != null) {
            Text(tr("预计排卵日 {0} 月 {1} 日，易孕期 {2} 日到 {3} 日", f.ovulation.monthValue, f.ovulation.dayOfMonth, f.fertileFrom?.dayOfMonth, f.fertileTo?.dayOfMonth),
                fontSize = 12.sp, color = P.purple)
        }
        if (f.current != null) {
            Gap(8.dp)
            Text(tr("今天的关怀：{0}", Period.tipOfDay(Period.careTips)), fontSize = 13.sp, color = P.pink)
        }
    }
    Gap()
    MCard {
        Row(verticalAlignment = Alignment.CenterVertically) {
            RoundIcon(Ic.Back, desc = tr("上个月")) { monthKey = month.minusMonths(1).toString() }
            Text(tr("{0} 年 {1} 月", month.year, month.monthValue), Modifier.weight(1f), fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = P.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            RoundIcon(Ic.Next, desc = tr("下个月")) { monthKey = month.plusMonths(1).toString() }
        }
        Gap(10.dp)
        Row(Modifier.fillMaxWidth()) {
            listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日")).forEach {
                Text(it, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            }
        }
        val first = month.atDay(1)
        val lead = first.dayOfWeek.value - 1
        val cells = lead + month.lengthOfMonth()
        val predicted = mutableSetOf<LocalDate>()
        coming.forEach { c -> repeat(f.periodLen) { predicted += c.start.plusDays(it.toLong()) } }
        val fertile = mutableSetOf<LocalDate>()
        if (showOvulation) coming.forEach { c -> repeat(7) { fertile += c.fertileFrom.plusDays(it.toLong()) } }
        val marked = priv.periodDays.toSet()
        val noted = priv.notes.map { it.day }.toSet()
        for (row in 0 until (cells + 6) / 7) {
            Row(Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val idx = row * 7 + col - lead
                    Box(Modifier.weight(1f).aspectRatio(1f).padding(2.dp), contentAlignment = Alignment.Center) {
                        if (idx in 0 until month.lengthOfMonth()) {
                            val d = month.atDay(idx + 1)
                            val isMarked = d.toString() in marked
                            val bg = when {
                                isMarked -> P.pink
                                d in predicted -> P.pinkSoft
                                d in fertile -> P.purple.copy(alpha = 0.25f)
                                else -> Color.Transparent
                            }
                            Box(
                                Modifier.fillMaxWidth().aspectRatio(1f).clip(CircleShape).background(bg)
                                    .then(if (d == today) Modifier.border(2.dp, P.mint, CircleShape) else Modifier)
                                    .clickable { day = d },
                                contentAlignment = Alignment.Center,
                            ) {
                                Text("${d.dayOfMonth}", fontSize = 14.sp, color = if (isMarked) Color.White else P.ink)
                                if (d.toString() in noted) Box(Modifier.align(Alignment.BottomCenter).padding(bottom = 3.dp)
                                    .size(4.dp).clip(CircleShape).background(if (isMarked) Color.White else P.pink))
                            }
                        }
                    }
                }
            }
        }
        Gap(8.dp)
        HRow(gap = 14.dp) {
            Legend(P.pink, tr("经期")); Legend(P.pinkSoft, tr("预测"))
            if (showOvulation) Legend(P.purple.copy(alpha = 0.25f), tr("易孕期"))
        }
        // 刚标了第一天：可以一下补齐，补错了能撤
        fresh?.let { runCatching { LocalDate.parse(it) }.getOrNull() }?.let { first ->
            val more = remember(priv, first) { PeriodLog.missing(priv, first) }
            if (more.isNotEmpty()) FillBar(tr("按平时 {0} 天补齐", more.size + 1), tr("补齐")) { Actions.period(ctx) { PeriodLog.fill(it, first) } }
            else if (priv.periodAuto.isNotEmpty()) FillBar(tr("已经补齐 {0} 天", priv.periodAuto.size + 1), tr("撤销")) { Actions.period(ctx) { PeriodLog.undoFill(it) } }
        }
    }
    day?.let { DaySheet(it, onMark = { on -> fresh = if (on) it.toString() else null }) { day = null } }
}

/** 日历下面的一条：左边说明，右边一个动作 */
@Composable
private fun FillBar(text: String, act: String, onClick: () -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 12.dp).mdBlock(P.pink).clickable(onClickLabel = act, onClick = onClick).padding(horizontal = 12.dp, vertical = 10.dp),
        verticalAlignment = Alignment.CenterVertically) {
        Text(text, Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
        Text(act, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.mintDeep)
    }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, color = P.sub)
    }
}

private const val MEMO_MAX = 200

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaySheet(d: LocalDate, onMark: (Boolean) -> Unit, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val toast = toaster()
    val priv by Store.private.collectAsState()
    val key = d.toString()
    val note = priv.notes.firstOrNull { it.day == key } ?: DayNote(key)
    val marked = key in priv.periodDays
    fun save(change: (DayNote) -> DayNote) {
        Store.updatePrivate { p -> p.copy(notes = p.notes.filterNot { it.day == key } + change(p.notes.firstOrNull { it.day == key } ?: DayNote(key))) }
        Store.update { Economy.record(it).first }
    }
    // 体温要连着点、备注要慢慢打：先放在这里，弹层关掉时一起存
    var temp by remember { mutableStateOf(note.temp) }
    var memo by remember { mutableStateOf(note.memo) }
    val nowTemp by rememberUpdatedState(temp); val nowMemo by rememberUpdatedState(memo)
    DisposableEffect(Unit) {
        val t0 = temp; val m0 = memo
        onDispose { val m = nowMemo.trim(); if (nowTemp != t0 || m != m0) save { it.copy(temp = nowTemp, memo = m) } }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("{0} 月 {1} 日", d.monthValue, d.dayOfMonth)) },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                ToggleRow(tr("这天是经期"), checked = marked) { toast(Actions.togglePeriodDay(ctx, key)); onMark(!marked) }
                @Composable fun pick(title: String, names: List<String>, on: (Int) -> Boolean, tap: (Int) -> Unit) {
                    Text(title, fontSize = 13.sp, color = P.sub)
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        names.forEachIndexed { i, s -> Pill(s, on(i)) { tap(i) } }
                    }
                    Gap(8.dp)
                }
                // 再点一次已经选的就是取消
                if (marked) {
                    pick(tr("流量"), PeriodReport.flows, { note.flow == it + 1 }) { i -> save { it.copy(flow = if (it.flow == i + 1) 0 else i + 1) } }
                    pick(tr("痛感"), PeriodReport.pains, { PeriodLog.pain(note) == it }) { i -> save { PeriodLog.setPain(it, if (PeriodLog.pain(it) == i) null else i) } }
                }
                pick(tr("身体"), PeriodLog.symptoms.map { it.name }, { PeriodLog.symptoms[it].key in note.symptoms }) { i ->
                    val k = PeriodLog.symptoms[i].key; save { it.copy(symptoms = if (k in it.symptoms) it.symptoms - k else it.symptoms + k) }
                }
                pick(tr("心情"), PeriodLog.moods.map { it.name }, { PeriodLog.moods[it].key in note.moods }) { i ->
                    val k = PeriodLog.moods[i].key; save { it.copy(moods = if (k in it.moods) it.moods - k else it.moods + k) }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(tr("基础体温"), fontSize = 13.sp, color = P.sub)
                        if (temp != null) Text(tr("清空"), Modifier.clickable { temp = null }.padding(vertical = 4.dp), fontSize = 13.sp, color = P.mintDeep)
                    }
                    RoundIcon(Ic.Minus, desc = tr("{0}减少", tr("基础体温"))) { temp = PeriodLog.stepTemp(temp, false) }
                    Text(temp?.let { PeriodLog.tempText(it) } ?: tr("没量"), Modifier.width(82.dp), fontSize = 15.sp, color = if (temp == null) P.sub else P.mintDeep,
                        fontWeight = FontWeight.SemiBold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
                    RoundIcon(Ic.Plus, desc = tr("{0}增加", tr("基础体温"))) { temp = PeriodLog.stepTemp(temp, true) }
                }
                Gap(8.dp)
                OutlinedTextField(memo, { memo = it.take(MEMO_MAX) }, Modifier.fillMaxWidth(), label = { Text(tr("备注")) }, maxLines = 5)
                Text("${memo.length} / $MEMO_MAX", Modifier.align(Alignment.End), fontSize = 11.sp, color = P.sub)
            }
        },
        confirmButton = { TextButton(onClose) { Text(tr("完成")) } },
    )
}

/** 关心 TA：所有人都能用（入口在便签页顶上）。帮伴侣、家人、朋友记经期，到时提醒你多照顾 TA */
@Composable
fun CarePage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("关心 TA")) {
        MCard(padding = 12.dp) {
            ToggleRow(tr("提醒我关心 TA"), tr("TA 经期前 2 天提醒你备好红糖、少惹 TA 生气；经期中每天一条照顾 TA 的小建议"),
                cfg.settings.careModeOn) { v ->
                Store.update { it.copy(settings = it.settings.copy(careModeOn = v)) }
                Reminders.reschedule(ctx)
            }
        }
        Gap(10.dp)
        CareSection()
        Gap()
        Text(tr("预测根据你替 TA 记的日期推算，仅供参考。这些记录只存在你手机上，不会通知对方。"), fontSize = 12.sp, color = P.sub)
    }
}

@Composable
private fun CareSection() {
    val ctx = LocalContext.current
    val toast = toaster()
    val priv by Store.private.collectAsState()
    var editing by remember { mutableStateOf<CarePerson?>(null) }
    if (priv.care.isEmpty()) {
        MCard { Text(tr("帮伴侣或家人记经期，到时候提醒你多照顾 TA。这些记录只是你替 TA 记的，不会通知对方。"), fontSize = 14.sp, color = P.sub) }
        Gap(10.dp)
    }
    priv.care.forEach { c ->
        val next = Period.careNext(c)
        val inP = Period.careInPeriod(c)
        MCard(Modifier.padding(bottom = 10.dp).clickable { editing = c }) {
            HRow {
                Icon(Ic.Heart, null, Modifier.size(22.dp), tint = P.pink)
                Column(Modifier.weight(1f)) {
                    Text(c.name, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                    Text(
                        when {
                            next == null -> tr("还没填最近一次开始日期")
                            inP -> tr("TA 正在经期 · {0}", Period.tipOfDay(Period.careTaTips))
                            else -> tr("下次大约 {0} 月 {1} 日（{2} 天后）", next.monthValue, next.dayOfMonth, Period.daysUntil(next))
                        }, fontSize = 13.sp, color = P.sub,
                    )
                }
                Icon(Ic.Edit, null, Modifier.size(18.dp), tint = P.sub)
            }
        }
    }
    GhostButton(tr("添加要关心的人"), icon = Ic.Plus) { editing = CarePerson(UUID.randomUUID().toString(), "") }

    editing?.let { c0 ->
        var name by remember(c0.id) { mutableStateOf(c0.name) }
        var start by remember(c0.id) { mutableStateOf(c0.lastStart) }
        var cycle by remember(c0.id) { mutableStateOf(c0.cycle) }
        var len by remember(c0.id) { mutableStateOf(c0.length) }
        val isNew = priv.care.none { it.id == c0.id }
        AlertDialog(
            onDismissRequest = { editing = null },
            title = { Text(if (isNew) tr("添加要关心的人") else tr("编辑")) },
            text = {
                Column {
                    OutlinedTextField(name, { name = it.take(10) }, label = { Text(tr("称呼，比如老婆、妈妈")) }, singleLine = true)
                    Gap(8.dp)
                    BirthdayRowLike(tr("最近一次开始"), start) { start = it }
                    StepperRow(tr("周期"), cycle, 1, 20, 45, tr("天")) { cycle = it }
                    StepperRow(tr("经期"), len, 1, 2, 10, tr("天")) { len = it }
                }
            },
            confirmButton = {
                TextButton({
                    if (name.isNotBlank()) {
                        val c = c0.copy(name = name.trim(), lastStart = start, cycle = cycle, length = len)
                        Store.updatePrivate { p -> p.copy(care = p.care.filterNot { it.id == c.id } + c) }
                        // 加第一个人时自动打开提醒
                        if (isNew && priv.care.isEmpty()) Store.update { it.copy(settings = it.settings.copy(careModeOn = true)) }
                        Store.update { Economy.record(it).first }
                        Reminders.reschedule(ctx)
                        toast(tr("保存好了"))
                    }
                    editing = null
                }) { Text(tr("保存")) }
            },
            dismissButton = {
                if (!isNew) TextButton({
                    Store.updatePrivate { p -> p.copy(care = p.care.filterNot { it.id == c0.id }) }
                    editing = null
                }) { Text(tr("删除"), color = P.danger) }
                else TextButton({ editing = null }) { Text(tr("取消")) }
            },
        )
    }
}

/** 选日期的一行（复用生日的日期选择框） */
@Composable
private fun BirthdayRowLike(title: String, value: String?, onChange: (String?) -> Unit) {
    var open by remember { mutableStateOf(false) }
    ValueRow(title, value ?: tr("选择日期")) { open = true }
    if (open) DateDialog({ open = false }, initial = value) { onChange(it); open = false }
}


