package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.logic.Weekly
import java.time.LocalDate

private val WEEK_CN = listOf(tr("一"), tr("二"), tr("三"), tr("四"), tr("五"), tr("六"), tr("日"))

/** 统计 → 趋势和周报：宠物讲一段小结，喝水曲线，睡觉时段。只摆记录，不打分 */
@Composable
fun ReportPage() {
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val thisWeek = Weekly.weekStart(today)
    var back by remember { mutableIntStateOf(0) }
    var month by remember { mutableStateOf(false) }
    val start = thisWeek.minusWeeks(back.toLong())
    val goal = cfg.settings.waterGoalMl
    val meals = cfg.profile.meals.size
    val r = remember(priv, start, today, goal, meals) { Weekly.report(priv, start, today, goal, meals) }
    val last = remember(priv, start, today, goal, meals) { Weekly.report(priv, start.minusWeeks(1), today, goal, meals) }
    PageScaffold(tr("趋势和周报")) {
        Row(Modifier.fillMaxWidth().padding(top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(tr("‹ 上一周"), Modifier.clickable(enabled = back < 52) { back++ }.padding(8.dp), fontSize = 14.sp, color = P.mintDeep)
            Text(start.plusDays(6).let { "${start.monthValue}/${start.dayOfMonth} – ${it.monthValue}/${it.dayOfMonth}" }, Modifier.weight(1f), fontSize = 16.sp, fontWeight = FontWeight.SemiBold, color = P.ink, textAlign = TextAlign.Center)
            Text(tr("下一周 ›"), Modifier.clickable(enabled = back > 0) { back-- }.padding(8.dp), fontSize = 14.sp, color = if (back > 0) P.mintDeep else P.line)
        }
        Gap(8.dp)
        val pet = PetSim.outing(cfg) ?: cfg.pets.firstOrNull()
        MCard {
            Row(verticalAlignment = Alignment.CenterVertically) {
                pet?.let { PetSprite(it.species, "idle", 84.dp, outfits = it.worn); Spacer(Modifier.width(12.dp)) }
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                    Text(pet?.let { tr("{0}说", it.name) } ?: tr("这一周"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.mintDeep)
                    Weekly.summary(r, last, back == 0).forEach { Text(it, fontSize = 14.sp, lineHeight = 20.sp, color = P.ink) }
                }
            }
        }
        SectionTitle(tr("喝水"))
        MCard(padding = 12.dp) {
            HRow {
                Pill(tr("这一周"), !month) { month = false }
                Pill(tr("30 天"), month) { month = true }
            }
            Gap(10.dp)
            val end = minOf(start.plusDays(6), today)
            val data = remember(priv.water, end, month, start) {
                if (month) Weekly.waterTrend(priv, end, 30)
                else Weekly.waterByDay(priv).let { by -> (0L..6L).map { start.plusDays(it) }.map { it to (by[it] ?: 0) } }
            }
            WaterBars(data, goal, today)
            Gap(6.dp)
            Text(tr("虚线是每天目标 {0}ml，深色的是到了目标的日子。", goal), fontSize = 12.sp, color = P.sub)
        }
        if (r.drinks.size > 1 || r.drinks.any { it.first.key != "water" }) {
            Gap(10.dp)
            MCard(padding = 12.dp) {
                Text(tr("这一周喝的是"), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
                val sum = r.drinks.sumOf { it.second }.coerceAtLeast(1)
                r.drinks.forEach { (k, ml) ->
                    Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                        Text(k.name, Modifier.width(44.dp), fontSize = 13.sp, color = P.ink)
                        Column(Modifier.weight(1f)) { MdMeter(ml * 100f / sum, P.blue, warnBelow = 0f) }
                        Text("${ml}ml", Modifier.width(72.dp), fontSize = 12.sp, color = P.sub, textAlign = TextAlign.End)
                    }
                }
            }
        }
        SectionTitle(tr("睡觉"))
        MCard(padding = 12.dp) {
            if (r.nights.isEmpty()) Text(tr("这一周还没有记全的晚上。睡前点「我去睡了」，早上再记起床，就能看到睡了多久。"), fontSize = 13.sp, color = P.sub)
            else {
                SleepBars(start, r.nights)
                Gap(6.dp)
                Text(tr("每条是一晚，从睡着到起床。"), fontSize = 12.sp, color = P.sub)
            }
        }
        SectionTitle(tr("这一周还做了"))
        MCard(padding = 12.dp) {
            Text(tr("吃饭记了 {0} 餐（按现在的饭点是 {1} 餐）", r.meals, r.mealPlan), fontSize = 14.sp, color = P.ink)
            Text(tr("其他提醒完成了 {0} 次", r.customs), Modifier.padding(top = 6.dp), fontSize = 14.sp, color = P.ink)
        }
        Gap(10.dp)
        Text(tr("这些都是按你自己记的内容算的，只存在这台手机上，不代表健康建议。"), fontSize = 12.sp, color = P.sub)
    }
}

private fun md(d: LocalDate) = tr("{0}月{1}日", d.monthValue, d.dayOfMonth)

@Composable
private fun WaterBars(data: List<Pair<LocalDate, Int>>, goal: Int, today: LocalDate) {
    val blue = P.blue; val dash = P.sub
    val top = maxOf(goal * 1.15f, data.maxOf { it.second }.toFloat()).coerceAtLeast(1f)
    val week = data.size <= 7
    val say = tr("喝水：") + data.filter { it.second > 0 }.joinToString(tr("，")) { tr("{0} {1} 毫升", md(it.first), it.second) }.ifEmpty { tr("没有记录") }
    if (week) Row(Modifier.fillMaxWidth()) {
        data.forEach { (d, ml) -> Text(if (ml > 0) "$ml" else if (d.isAfter(today)) "" else "–", Modifier.weight(1f), fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center, maxLines = 1) }
    }
    Canvas(Modifier.fillMaxWidth().height(120.dp).padding(top = 4.dp).semantics { contentDescription = say }) {
        val slot = size.width / data.size
        val w = (slot * .62f).coerceAtMost(26.dp.toPx())
        data.forEachIndexed { i, (_, ml) ->
            if (ml > 0) {
                val h = size.height * ml / top
                drawRoundRect(if (ml >= goal) blue else blue.copy(alpha = .45f), Offset(slot * i + (slot - w) / 2, size.height - h), Size(w, h), CornerRadius(minOf(w / 3, 5.dp.toPx())))
            }
        }
        val y = size.height * (1 - goal / top)
        drawLine(dash.copy(alpha = .7f), Offset(0f, y), Offset(size.width, y), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (week) data.forEach { (d, _) ->
            Text(WEEK_CN[d.dayOfWeek.value - 1], Modifier.weight(1f), fontSize = 12.sp, textAlign = TextAlign.Center,
                color = if (d == today) P.pink else P.sub, fontWeight = if (d == today) FontWeight.Bold else FontWeight.Normal)
        } else {
            Text(md(data.first().first), fontSize = 11.sp, color = P.sub)
            Spacer(Modifier.weight(1f))
            Text(md(data[data.size / 2].first), fontSize = 11.sp, color = P.sub)
            Spacer(Modifier.weight(1f))
            Text(md(data.last().first), fontSize = 11.sp, color = P.sub)
        }
    }
}

/** 一晚一条横条，左边是傍晚、右边是中午；刻度按这一周最早睡和最晚起取整点 */
@Composable
private fun SleepBars(start: LocalDate, nights: List<Weekly.Night>) {
    val purple = P.purple; val line = P.line
    val from = nights.minOf { Weekly.fromNoon(it.bedAt) } / 60 * 60
    val to = (nights.maxOf { Weekly.fromNoon(it.bedAt) + it.minutes } + 59) / 60 * 60
    val span = (to - from).coerceAtLeast(60)
    fun hour(m: Int) = tr("{0}点", (m / 60 + 12) % 24)
    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 76.dp, bottom = 4.dp)) {
        Text(hour(from), fontSize = 11.sp, color = P.sub)
        Spacer(Modifier.weight(1f))
        Text(hour(to), fontSize = 11.sp, color = P.sub)
    }
    (0L..6L).map { start.plusDays(it) }.forEach { d ->
        val n = nights.firstOrNull { it.day == d }
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(WEEK_CN[d.dayOfWeek.value - 1], Modifier.width(28.dp), fontSize = 12.sp, color = P.sub)
            Canvas(Modifier.weight(1f).height(14.dp).semantics { contentDescription = n?.let { tr("{0} 睡，{1} 起", Time.hm(it.bedAt), Time.hm(it.wakeAt)) } ?: tr("没记全") }) {
                drawRoundRect(line.copy(alpha = .5f), Offset(0f, size.height * .4f), Size(size.width, size.height * .2f), CornerRadius(size.height))
                if (n != null) {
                    val a = (Weekly.fromNoon(n.bedAt) - from) / span.toFloat()
                    drawRoundRect(purple, Offset(size.width * a, 0f), Size(size.width * n.minutes / span, size.height), CornerRadius(size.height / 2))
                }
            }
            Text(n?.let { Weekly.hours(it.minutes).replace(tr(" 小时"), tr("时")).replace(tr(" 分"), tr("分")) } ?: tr("没记全"), Modifier.width(76.dp), fontSize = 12.sp,
                color = if (n != null) P.ink else P.sub, textAlign = TextAlign.End, maxLines = 1)
        }
    }
}
