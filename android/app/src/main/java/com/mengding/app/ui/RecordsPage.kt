package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.data.Store
import com.mengding.app.data.WaterLog
import com.mengding.app.logic.Actions
import com.mengding.app.logic.Meals
import com.mengding.app.logic.Records
import com.mengding.app.logic.Time

/** 选时间的请求：标题、默认时间、选好后做什么 */
private class Ask(val title: String, val initial: String, val onPick: (String) -> Unit)

/** 改今天和昨天的喝水、吃饭、睡觉记录：删掉记错的，补上忘记的 */
@Composable
fun RecordsPage() {
    val ctx = LocalContext.current
    val toast = toaster()
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    var yesterday by remember { mutableStateOf(false) }
    var ask by remember { mutableStateOf<Ask?>(null) }
    var meal by remember { mutableStateOf<String?>(null) }   // 正在补记、修改哪一餐
    val day = if (yesterday) Time.today().minusDays(1) else Time.today()
    val cup = cfg.settings.cupMl.coerceIn(100, 400)

    /** 不能记到还没到的时间 */
    fun past(t: Long): Boolean = (t <= Time.now()).also { if (!it) toast(tr("这个时间还没到呢")) }

    PageScaffold(tr("改记录")) {
        HRow {
            Pill(tr("今天"), !yesterday) { yesterday = false }
            Pill(tr("昨天"), yesterday) { yesterday = true }
        }
        Text(tr("今天的喝水达标奖励会跟着改；补记昨天的不加萌点，也不影响连续天数。"), Modifier.padding(top = 8.dp), fontSize = 12.sp, color = P.sub)

        val water = Records.waterOn(priv, day)
        val total = water.sumOf { it.ml }
        SectionTitle(tr("喝水（共 {0}ml）", total))
        MCard(padding = 12.dp) {
            if (water.isEmpty()) Text(tr("没有记录"), fontSize = 14.sp, color = P.sub)
            water.forEach { w ->
                Line(Time.hm(w.t), (if (w.kind == "water") "" else com.mengding.app.logic.Drinks.name(w.kind) + " ") + "${w.ml}ml") { Actions.editRecords(ctx) { Records.removeWater(it, w) } }
            }
            Gap(8.dp)
            GhostButton(tr("补记一杯 {0}ml", cup), icon = Ic.Plus) {
                val no = Actions.waterRejection(total, cup, Actions.waterCap())
                if (no != null) toast(no)
                else ask = Ask(tr("几点喝的"), if (yesterday) "12:00" else Time.hm(Time.now())) { hm ->
                    val t = Time.at(day, hm)
                    if (past(t)) Actions.editRecords(ctx) { Records.addWater(it, WaterLog(t, cup)) }
                }
            }
        }

        SectionTitle(tr("吃饭"))
        MCard(padding = 12.dp) {
            val logs = priv.meals.filter { it.day == day.toString() }
            // 改过饭点名字的话，旧名字下的记录也要能看到、能删
            val plan = cfg.profile.meals
            (plan.map { it.label } + logs.map { it.label }).distinct().forEach { label ->
                val log = logs.firstOrNull { it.label == label }
                val old = log?.let { Time.hm(it.t) }
                val set = Meals.time(plan, label)
                if (meal == label) MealDialog(tr("记录{0}", tr(label)), old ?: set ?: "12:00", log?.note.orEmpty(), canEditTime = true,
                    saveLabel = if (log == null) tr("记下") else tr("保存"), onDismiss = { meal = null }) { hm, note ->
                    val t = Time.at(day, hm)
                    // 设定时间、原来记的时间还没到也能记（提前打卡），自己另选的时间才要求已经过了
                    if (hm == set || hm == old || past(t)) { Actions.editRecords(ctx) { Records.setMeal(it, day, label, if (log != null && hm == old) log.t else t, note) }; meal = null }
                }
                Line(tr(label), listOfNotNull(old, log?.note?.takeIf { it.isNotBlank() }).joinToString(" ").ifEmpty { tr("没记") }, edit = { meal = label },
                    onDelete = log?.let { { Actions.editRecords(ctx) { Records.setMeal(it, day, label, null) } } })
            }
        }

        // 睡觉按「哪一晚」记：今天这页改的是昨晚
        val night = day.minusDays(1)
        val s = priv.sleeps.firstOrNull { it.day == night.toString() }
        SectionTitle(if (yesterday) tr("前晚睡觉") else tr("昨晚睡觉"))
        MCard(padding = 12.dp) {
            Line(tr("几点睡"), s?.bedAt?.let { Time.hm(it) } ?: tr("没记"), edit = {
                ask = Ask(tr("几点睡的"), s?.bedAt?.let { Time.hm(it) } ?: cfg.profile.sleep) { hm ->
                    val t = Records.bedAt(night, hm)
                    if (s?.wakeAt != null && t >= s.wakeAt) toast(tr("要早于起床时间"))
                    else if (past(t)) Actions.editRecords(ctx) { p -> Records.setSleep(p, night) { it.copy(bedAt = t) } }
                }
            }, onDelete = s?.bedAt?.let { { Actions.editRecords(ctx) { p -> Records.setSleep(p, night) { it.copy(bedAt = null) } } } })
            Line(tr("几点起"), s?.wakeAt?.let { Time.hm(it) } ?: tr("没记"), edit = {
                ask = Ask(tr("几点起的"), s?.wakeAt?.let { Time.hm(it) } ?: cfg.profile.wake) { hm ->
                    val t = Records.wakeAt(night, hm)
                    if (s?.bedAt != null && t <= s.bedAt) toast(tr("要晚于睡觉时间"))
                    else if (past(t)) Actions.editRecords(ctx) { p -> Records.setSleep(p, night) { it.copy(wakeAt = t) } }
                }
            }, onDelete = s?.wakeAt?.let { { Actions.editRecords(ctx) { p -> Records.setSleep(p, night) { it.copy(wakeAt = null, quality = 0) } } } })
        }
    }
    ask?.let { a -> TimeDialog(a.initial, a.title, onDismiss = { ask = null }) { hm -> ask = null; a.onPick(hm) } }
}

/** 一行记录：名字、内容、改、删 */
@Composable
private fun Line(title: String, value: String, edit: (() -> Unit)? = null, onDelete: (() -> Unit)?) {
    Row(Modifier.fillMaxWidth().padding(vertical = 2.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(title, Modifier.weight(1f), fontSize = 15.sp, color = P.ink)
        // 内容可能很长（吃了什么）：只占一行，不把后面的按钮挤掉
        Text(value, Modifier.weight(1.4f), fontSize = 14.sp, color = P.sub, textAlign = androidx.compose.ui.text.style.TextAlign.End, maxLines = 1, overflow = androidx.compose.ui.text.style.TextOverflow.Ellipsis)
        if (edit != null) TextButton(edit) { Text(if (value == tr("没记")) tr("补记") else tr("改")) }
        if (onDelete != null) TextButton(onDelete) { Text(tr("删除"), color = P.danger) }
    }
}
