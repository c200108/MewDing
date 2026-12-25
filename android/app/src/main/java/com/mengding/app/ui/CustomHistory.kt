package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.CustomHistory
import com.mengding.app.logic.Time
import java.time.LocalDate
import java.time.YearMonth

/** 自定义提醒 → 完成记录：一个月一张日历，点哪天看那天几点做的 */
@Composable
fun CustomHistoryPage(first: String) {
    val priv by Store.private.collectAsState()
    if (priv.customs.isEmpty()) { LaunchedEffect(Unit) { Nav.back() }; return }
    var id by remember { mutableStateOf(first) }
    val r = priv.customs.firstOrNull { it.id == id } ?: priv.customs.first()
    val today = Time.today()
    val now = YearMonth.from(today)
    var month by remember { mutableStateOf(now) }
    var picked by remember(r.id, month) { mutableStateOf(if (month == now) today else null) }
    val logs = remember(priv.customLog, r.id) { priv.customLog.filter { it.id == r.id }.groupBy { it.day } }
    val oldest = logs.keys.minOrNull()?.let { runCatching { YearMonth.from(LocalDate.parse(it)) }.getOrNull() } ?: now
    PageScaffold(tr("完成记录")) {
        if (priv.customs.size > 1) {
            Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                priv.customs.forEach { c -> Pill(c.name, c.id == r.id) { id = c.id } }
            }
            Gap(6.dp)
        }
        MonthSwitcher(month, canPrev = month > oldest, canNext = month < now) { month = it }
        Gap(8.dp)
        MCard(padding = 10.dp) {
            Row(Modifier.fillMaxWidth()) {
                listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日")).forEach { Text(it, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = TextAlign.Center) }
            }
            Gap(4.dp)
            val lead = month.atDay(1).dayOfWeek.value - 1
            for (row in 0 until (lead + month.lengthOfMonth() + 6) / 7) Row(Modifier.fillMaxWidth()) {
                for (col in 0..6) {
                    val i = row * 7 + col - lead
                    Box(Modifier.weight(1f).padding(2.dp)) {
                        if (i in 0 until month.lengthOfMonth()) {
                            val d = month.atDay(i + 1)
                            DayCell(d, CustomHistory.of(r, logs[d.toString()].orEmpty()), d == picked, d == today, d.isAfter(today)) { picked = d }
                        }
                    }
                }
            }
            Gap(6.dp)
            val m = remember(logs, month, r) { CustomHistory.month(r, logs, month) }
            Text(tr("满色是全部做完，浅色是做了一部分，「跳」是那天选了跳过，空着是没有记录。"), fontSize = 12.sp, color = P.sub)
            Text(tr("这个月有 {0} 天做了，一共 {1} 次。", m.days, m.times), Modifier.padding(top = 4.dp), fontSize = 13.sp, color = P.ink)
        }
        picked?.let { d ->
            SectionTitle(tr("{0}月{1}日", d.monthValue, d.dayOfMonth))
            MCard(padding = 12.dp) {
                val list = logs[d.toString()].orEmpty().sortedBy { it.t }
                if (list.isEmpty()) Text(tr("这天没有记录"), fontSize = 14.sp, color = P.sub)
                list.forEach { l ->
                    Text(when {
                        l.skipped -> tr("{0} 选了今天跳过", Time.hm(l.t))
                        l.slot.isNotEmpty() && r.mode != "interval" -> tr("{0} 完成（{1} 那次）", Time.hm(l.t), l.slot)
                        else -> tr("{0} 完成", Time.hm(l.t))
                    }, Modifier.padding(vertical = 4.dp), fontSize = 14.sp, color = P.ink)
                }
            }
        }
    }
}

@Composable
private fun DayCell(d: LocalDate, s: CustomHistory.Day, picked: Boolean, today: Boolean, future: Boolean, onClick: () -> Unit) {
    val full = s.state == CustomHistory.State.DONE
    val bg = when {
        future -> Color.Transparent
        full -> P.mintDeep
        s.state == CustomHistory.State.PART -> P.mint.copy(alpha = .35f)
        else -> P.line.copy(alpha = .4f)
    }
    val shape = RoundedCornerShape(8.dp)
    Column(
        Modifier.fillMaxWidth().height(46.dp).clip(shape).background(bg)
            .then(if (picked) Modifier.border(2.dp, P.pink, shape) else Modifier)
            .clickable(enabled = !future, onClick = onClick),
        horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center,
    ) {
        Text("${d.dayOfMonth}", fontSize = 12.sp, fontWeight = if (today) FontWeight.Bold else FontWeight.Normal,
            color = if (full) P.cream else if (future) P.sub.copy(alpha = .5f) else if (today) P.pink else P.ink)
        val t = when (s.state) {
            CustomHistory.State.DONE, CustomHistory.State.PART -> if (s.total > 1) "${s.done}/${s.total}" else if (s.total == 0) tr("{0}次", s.done) else "✓"
            CustomHistory.State.SKIP -> tr("跳")
            CustomHistory.State.NONE -> ""
        }
        if (t.isNotEmpty()) Text(t, fontSize = 10.sp, maxLines = 1, color = if (full) P.cream else P.sub)
    }
}
