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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import com.mengding.app.data.CarePerson
import com.mengding.app.data.DayNote
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Economy
import com.mengding.app.logic.Period
import com.mengding.app.logic.Time
import com.mengding.app.notify.Reminders
import java.time.LocalDate
import java.time.YearMonth
import java.util.UUID

@Composable
fun PeriodScreen() {
    val cfg by Store.config.collectAsState()
    PageScaffold(tr("经期")) {
        MyPeriod(cfg.settings.ovulationShown)
        Gap(10.dp)
        Text(tr("想帮伴侣、家人或朋友记经期，可以用「我的」里的「关心 TA」。"), fontSize = 12.sp, color = P.sub)
        Gap()
        Text(tr("预测根据你的记录推算，仅供参考，不能用于避孕或医疗判断。"), fontSize = 12.sp, color = P.sub)
    }
}

@Composable
private fun MyPeriod(showOvulation: Boolean) {
    val priv by Store.private.collectAsState()
    val f = Period.forecast(priv)
    var month by remember { mutableStateOf(YearMonth.now(Time.zone())) }
    var day by remember { mutableStateOf<LocalDate?>(null) }
    val today = Time.today()

    MCard {
        Text(
            when {
                f.current != null -> tr("经期第 {0} 天", java.time.temporal.ChronoUnit.DAYS.between(f.current.start, today) + 1)
                f.nextStart == null -> tr("还没有记录")
                else -> tr("距离下次经期约 {0} 天", Period.daysUntil(f.nextStart))
            }, fontSize = 22.sp, fontWeight = FontWeight.Bold, color = P.ink,
        )
        Gap(4.dp)
        Text(
            if (f.nextStart == null) tr("在下面的日历上点一下经期开始的那天，标记为经期。")
            else tr("预计 {0} 月 {1} 日开始 · 周期约 {2} 天 · 经期约 {3} 天", f.nextStart.monthValue, f.nextStart.dayOfMonth, f.cycleLen, f.periodLen),
            fontSize = 13.sp, color = P.sub,
        )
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
            RoundIcon(Ic.Back, desc = tr("上个月")) { month = month.minusMonths(1) }
            Text(tr("{0} 年 {1} 月", month.year, month.monthValue), Modifier.weight(1f), fontSize = 16.sp,
                fontWeight = FontWeight.SemiBold, color = P.ink, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
            RoundIcon(Ic.Next, desc = tr("下个月")) { month = month.plusMonths(1) }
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
        f.nextStart?.let { s -> repeat(f.periodLen) { predicted += s.plusDays(it.toLong()) } }
        val fertile = mutableSetOf<LocalDate>()
        if (showOvulation && f.fertileFrom != null && f.fertileTo != null) {
            var d: LocalDate = f.fertileFrom
            while (!d.isAfter(f.fertileTo)) { fertile += d; d = d.plusDays(1) }
        }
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
    }
    day?.let { DaySheet(it) { day = null } }
}

@Composable
private fun Legend(c: Color, label: String) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(10.dp).clip(CircleShape).background(c))
        Spacer(Modifier.width(4.dp))
        Text(label, fontSize = 12.sp, color = P.sub)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DaySheet(d: LocalDate, onClose: () -> Unit) {
    val ctx = LocalContext.current
    val toast = toaster()
    val priv by Store.private.collectAsState()
    val key = d.toString()
    val note = priv.notes.firstOrNull { it.day == key } ?: DayNote(key)
    val marked = key in priv.periodDays
    fun save(n: DayNote) {
        Store.updatePrivate { p -> p.copy(notes = p.notes.filterNot { it.day == key } + n) }
        Store.update { Economy.record(it).first }
    }
    AlertDialog(
        onDismissRequest = onClose,
        title = { Text(tr("{0} 月 {1} 日", d.monthValue, d.dayOfMonth)) },
        text = {
            Column {
                ToggleRow(tr("这天是经期"), checked = marked) { toast(Actions.togglePeriodDay(ctx, key)) }
                if (marked) {
                    Text(tr("流量"), fontSize = 13.sp, color = P.sub)
                    HRow { listOf(tr("少"), tr("中"), tr("多")).forEachIndexed { i, s -> Pill(s, note.flow == i + 1) { save(note.copy(flow = i + 1)) } } }
                    Gap(8.dp)
                    Text(tr("痛感"), fontSize = 13.sp, color = P.sub)
                    HRow { listOf(tr("不痛"), tr("轻微"), tr("明显"), tr("很痛")).forEachIndexed { i, s -> Pill(s, note.pain == i) { save(note.copy(pain = i)) } } }
                }
                Gap(8.dp)
                Text(tr("心情"), fontSize = 13.sp, color = P.sub)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(tr("开心"), tr("平静"), tr("烦躁"), tr("低落"), tr("敏感")).forEach { m ->
                        Pill(m, m in note.moods) { save(note.copy(moods = if (m in note.moods) note.moods - m else note.moods + m)) }
                    }
                }
                Gap(8.dp)
                Text(tr("身体"), fontSize = 13.sp, color = P.sub)
                FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    listOf(tr("腹痛"), tr("腰酸"), tr("头痛"), tr("乳房胀痛"), tr("长痘"), tr("疲惫"), tr("失眠"), tr("食欲大")).forEach { m ->
                        Pill(m, m in note.symptoms) {
                            save(note.copy(symptoms = if (m in note.symptoms) note.symptoms - m else note.symptoms + m))
                        }
                    }
                }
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


