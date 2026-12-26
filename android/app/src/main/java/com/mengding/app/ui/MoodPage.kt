package com.mengding.app.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.Moods
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import java.time.LocalDate
import java.time.YearMonth

/** 首页「陪伴」→ 今日心情：选一个表情、写一句话；下面是当月的心情日历 */
@Composable
fun MoodPage() {
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val mine = priv.moods.firstOrNull { it.day == today.toString() }
    var pick by rememberSaveable(today.toString()) { mutableStateOf(mine?.mood) }
    var text by rememberSaveable(today.toString()) { mutableStateOf(mine?.text ?: "") }
    var month by rememberSaveable { mutableStateOf(YearMonth.from(today).toString()) }
    var seen by rememberSaveable { mutableStateOf(today.toString()) }
    val ym = YearMonth.parse(month)
    PageScaffold(tr("今日心情")) {
        MCard {
            Text(tr("今天感觉怎么样？"), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Gap(10.dp)
            Moods.all.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { m ->
                        val on = pick == m.key
                        Column(
                            Modifier.weight(1f).clip(RoundedCornerShape(14.dp)).background(if (on) P.mintSoft else Color.Transparent)
                                .border(if (on) 2.dp else 1.dp, if (on) P.mint else P.line, RoundedCornerShape(14.dp))
                                .clickable { pick = m.key }.semantics { selected(on) }.padding(vertical = 10.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                        ) {
                            Text(m.emoji, fontSize = 26.sp)
                            Text(m.name, fontSize = 13.sp, color = P.ink, maxLines = 1)
                        }
                    }
                }
            }
            OutlinedTextField(text, { text = it.take(Moods.MAX) }, Modifier.fillMaxWidth().heightIn(min = 72.dp),
                label = { Text(tr("想说点什么（可以不写）")) }, maxLines = 4)
            Gap(10.dp)
            PrimaryButton(if (mine == null) tr("记下来") else tr("改好了"), Modifier.fillMaxWidth(),
                enabled = pick != null && (mine == null || pick != mine.mood || text.trim() != mine.text)) {
                pick?.let { k -> Store.updatePrivate { Moods.set(it, today, k, text, Time.now()) }; seen = today.toString(); MdToasts.show(tr("记下了，今天还可以再改")) }
            }
            if (mine != null) TextButton({ Store.updatePrivate { Moods.clear(it, today) }; pick = null; text = "" }) { Text(tr("删掉今天这条")) }
            Text(tr("只存在这台手机上，跟着隐私锁一起保护。萌叮只帮你记着，不打分也不评价。"), fontSize = 12.sp, color = P.sub)
        }
        Gap(14.dp)
        MCard {
            MonthHead(ym) { month = it.toString() }
            Gap(8.dp)
            val byDay = priv.moods.filter { it.day.startsWith(month) }.associateBy { it.day }
            MonthGrid(ym) { d ->
                val log = byDay[d.toString()]
                val m = Moods.of(log?.mood)
                val say = tr("{0}月{1}日", d.monthValue, d.dayOfMonth) + (m?.let { "，" + it.name } ?: "")
                Box(
                    Modifier.fillMaxWidth().aspectRatio(1f).padding(2.dp).clip(RoundedCornerShape(10.dp))
                        .background(if (d.toString() == seen && log != null) P.mintSoft else Color.Transparent)
                        .then(if (d == today) Modifier.border(1.5.dp, P.mint, RoundedCornerShape(10.dp)) else Modifier)
                        .clickable(enabled = log != null) { seen = d.toString() }.semantics { contentDescription = say },
                    contentAlignment = Alignment.Center,
                ) {
                    if (m != null) Text(m.emoji, fontSize = 20.sp)
                    else Text("${d.dayOfMonth}", fontSize = 13.sp, color = if (d.isAfter(today)) P.line else P.sub)
                }
            }
            byDay[seen]?.let { log ->
                val d = LocalDate.parse(log.day)
                Gap(8.dp)
                Text(tr("{0}月{1}日", d.monthValue, d.dayOfMonth) + " " + (Moods.of(log.mood)?.let { it.emoji + it.name } ?: ""), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                if (log.text.isNotEmpty()) Text(log.text, fontSize = 14.sp, color = P.ink)
            }
        }
    }
}

private fun androidx.compose.ui.semantics.SemanticsPropertyReceiver.selected(on: Boolean) { this[androidx.compose.ui.semantics.SemanticsProperties.Selected] = on }

/** 月份标题和前后翻页 */
@Composable
private fun MonthHead(m: YearMonth, go: (YearMonth) -> Unit) = Row(verticalAlignment = Alignment.CenterVertically) {
    RoundIcon(Ic.Back, desc = tr("上个月")) { go(m.minusMonths(1)) }
    Text(tr("{0} 年 {1} 月", m.year, m.monthValue), Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink, textAlign = TextAlign.Center)
    RoundIcon(Ic.Next, desc = tr("下个月")) { go(m.plusMonths(1)) }
}

@Composable
private fun MonthGrid(m: YearMonth, cell: @Composable (LocalDate) -> Unit) = Column {
    Row(Modifier.fillMaxWidth()) {
        listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日")).forEach { Text(it, Modifier.weight(1f), fontSize = 12.sp, color = P.sub, textAlign = TextAlign.Center) }
    }
    val lead = m.atDay(1).dayOfWeek.value - 1
    for (row in 0 until (lead + m.lengthOfMonth() + 6) / 7) Row(Modifier.fillMaxWidth()) {
        for (col in 0..6) {
            val i = row * 7 + col - lead
            Box(Modifier.weight(1f)) { if (i in 0 until m.lengthOfMonth()) cell(m.atDay(i + 1)) }
        }
    }
}
