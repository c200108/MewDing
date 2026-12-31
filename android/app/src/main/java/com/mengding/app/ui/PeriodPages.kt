package com.mengding.app.ui

import android.provider.DocumentsContract
import android.view.WindowManager
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.MainActivity
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.PeriodLog
import com.mengding.app.logic.PeriodPdf
import com.mengding.app.logic.PeriodReport
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.widget.Refresh
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.LocalDate
import java.time.temporal.ChronoUnit

// ---------------- 只锁经期页 ----------------

/** 只锁经期这几页：离开就重新锁上，退到后台超过一分钟也锁上（MainActivity.onResume） */
object PeriodLock {
    /** 除了底部标签那一页，还有这几个子页面 */
    val PAGES = setOf("period_stats", "period_doctor", "period_set")
    var open by mutableStateOf(false)
}

/** inside：现在在不在经期那几页。锁着的时候，最近任务里也看不到内容，系统截屏也截不到 */
@Composable
internal fun PeriodGuard(inside: Boolean) {
    val cfg by Store.config.collectAsState()
    val window = (LocalContext.current as? android.app.Activity)?.window
    LaunchedEffect(inside) { if (!inside) PeriodLock.open = false }
    val hide = inside && cfg.settings.periodLock
    DisposableEffect(hide, window) {
        if (hide) window?.addFlags(WindowManager.LayoutParams.FLAG_SECURE)
        onDispose { if (hide) window?.clearFlags(WindowManager.LayoutParams.FLAG_SECURE) }
    }
}

@Composable
internal fun PeriodGate(content: @Composable () -> Unit) {
    val cfg by Store.config.collectAsState()
    if (!cfg.settings.periodLock || PeriodLock.open) { content(); return }
    val act = LocalContext.current as? MainActivity
    fun ask() {
        if (act == null) return
        if (act.canVerify()) act.verify(tr("解锁经期页")) { PeriodLock.open = true }
        else { MdToasts.show(tr("手机没有设置锁屏密码，这把锁暂时不起作用")); PeriodLock.open = true }
    }
    LaunchedEffect(Unit) { ask() }
    PageScaffold(tr("经期"), scroll = false) {
        Column(Modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Center) {
            Text(tr("这一页上锁了"), fontSize = 20.sp, fontWeight = FontWeight.Bold, color = P.ink)
            Gap(8.dp)
            Text(tr("验证身份后查看你的记录"), color = P.sub)
            Gap(24.dp)
            PrimaryButton(tr("解锁"), Modifier.width(180.dp), icon = Ic.Lock) { ask() }
        }
    }
}

// ---------------- 设置 ----------------

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun PeriodSetPage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val s = cfg.settings
    fun set(f: (com.mengding.app.data.Settings) -> com.mengding.app.data.Settings) { Store.update { it.copy(settings = f(it.settings)) }; Refresh.all(ctx) }
    PageScaffold(tr("经期设置")) {
        SectionTitle(tr("现在的状态"))
        MCard {
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                PeriodLog.states.forEach { (k, name) ->
                    Pill(name, if (k == PeriodLog.NORMAL) PeriodLog.active(priv) else priv.periodState == k) { Actions.period(ctx) { it.copy(periodState = k) } }
                }
            }
            Gap(8.dp)
            Text(tr("选「孕期中」或「调理中」时不预测、不提醒，日历照样能记。随时可以改回来。"), fontSize = 12.sp, color = P.sub)
        }
        SectionTitle(tr("提醒怎么写"))
        MCard {
            HRow {
                Pill(tr("日程提醒"), !s.periodPlain || s.disguise) { set { it.copy(periodPlain = false) } }
                Pill(tr("直接说"), s.periodPlain && !s.disguise) {
                    if (s.disguise) MdToasts.show(tr("「通知伪装」开着，先到「我的 → 隐私与数据」里关掉")) else set { it.copy(periodPlain = true) }
                }
            }
            Gap(8.dp)
            Text(when {
                s.disguise -> tr("你开着「通知伪装」，提醒写的是「该照顾自己啦」。")
                s.periodPlain -> tr("提醒会写明是经期。手机锁着的时候发来的，仍然只写「日程提醒」。")
                else -> tr("提醒只写「日程提醒」，不出现经期字样。")
            }, fontSize = 12.sp, color = P.sub)
        }
        SectionTitle(tr("显示和上锁"))
        MCard(padding = 12.dp) {
            ToggleRow(tr("显示排卵期和易孕期"), tr("默认不显示"), s.ovulationShown) { v -> set { it.copy(ovulationShown = v) } }
            Divider()
            ToggleRow(tr("只锁这一页"), tr("进经期页要验证指纹、面容或锁屏密码，最近任务里也看不到内容"), s.periodLock) { v ->
                val act = ctx as? MainActivity
                when {
                    !v -> set { it.copy(periodLock = false) }
                    act == null || !act.canVerify() -> MdToasts.show(tr("手机还没有设锁屏密码，没有打开。先到手机设置里设一个，再回来打开"))
                    else -> act.verify(tr("打开经期页的锁")) { PeriodLock.open = true; set { it.copy(periodLock = true) } }
                }
            }
        }
        Gap(10.dp)
        Text(tr("提前几天提醒、每日关怀，在「我的 → 提醒设置」里。"), fontSize = 12.sp, color = P.sub)
    }
}

// ---------------- 统计 ----------------

@Composable
fun PeriodStatsPage() {
    val priv by Store.private.collectAsState()
    val today = Time.today()
    val h = remember(priv, today) { PeriodLog.history(priv, today) }
    val temps = remember(priv, today) { PeriodLog.temps(priv, today.minusDays(TEMP_DAYS - 1), today) }
    val spells = remember(priv, today) { PeriodLog.spells(priv, today).takeLast(13).asReversed() }
    PageScaffold(tr("经期统计")) {
        SectionTitle(tr("周期长短"))
        MCard(padding = 12.dp) {
            if (h.list.isEmpty()) Text(tr("记满两次经期就能看到"), fontSize = 13.sp, color = P.sub)
            else {
                CycleBars(h.list)
                if (h.average != null) {
                    Gap(10.dp)
                    Row(Modifier.fillMaxWidth()) {
                        listOf(tr("平均") to h.average, tr("最长") to h.longest, tr("最短") to h.shortest).forEach { (name, v) ->
                            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                                Text(tr("{0} 天", v ?: "–"), fontSize = 17.sp, fontWeight = FontWeight.Bold, color = P.ink)
                                Text(name, fontSize = 12.sp, color = P.sub)
                            }
                        }
                    }
                }
                if (h.list.any { !it.counted }) { Gap(8.dp); Text(tr("浅色的短于 15 天或长于 60 天，多半是漏记，没有算进来。"), fontSize = 12.sp, color = P.sub) }
            }
        }
        SectionTitle(tr("基础体温"))
        MCard(padding = 12.dp) {
            if (temps.size < 3) Text(tr("再记几天就能看到曲线"), fontSize = 13.sp, color = P.sub)
            else TempCurve(temps)
        }
        SectionTitle(tr("每次经期"))
        MCard(padding = 12.dp) {
            if (spells.isEmpty()) Text(tr("还没有记录"), fontSize = 13.sp, color = P.sub)
            spells.forEachIndexed { i, s ->
                if (i > 0) Divider()
                Row(Modifier.fillMaxWidth().padding(vertical = 10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(s.start.toString(), Modifier.weight(1f), fontSize = 14.sp, color = P.ink)
                    Text(tr("{0} 天", s.days), fontSize = 14.sp, color = P.ink)
                    Text(s.next?.let { tr("周期 {0} 天", it) } ?: tr("最近一次"), Modifier.width(110.dp), fontSize = 13.sp, color = P.sub, textAlign = TextAlign.End)
                }
            }
        }
        Gap(10.dp)
        Text(tr("这些都是按你自己记的内容算的，只存在这台手机上，不代表健康建议。"), fontSize = 12.sp, color = P.sub)
    }
}

private const val TEMP_DAYS = 90L
private fun md(d: LocalDate) = "${d.monthValue}/${d.dayOfMonth}"

/** 每根是一个周期，上面写天数；画法和喝水那张一样 */
@Composable
private fun CycleBars(list: List<PeriodLog.Past>) {
    val on = P.pink
    val top = list.maxOf { it.length } * 1.05f
    val say = tr("周期长短") + tr("：") + list.joinToString(tr("，")) { it.start.toString() + " " + tr("{0} 天", it.length) }
    Row(Modifier.fillMaxWidth()) {
        list.forEach { Text("${it.length}", Modifier.weight(1f), fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center, maxLines = 1, softWrap = false) }
    }
    Canvas(Modifier.fillMaxWidth().height(110.dp).padding(top = 4.dp).semantics { contentDescription = say }) {
        val slot = size.width / list.size
        val w = (slot * .62f).coerceAtMost(26.dp.toPx())
        list.forEachIndexed { i, c ->
            val h = size.height * c.length / top
            drawRoundRect(if (c.counted) on else on.copy(alpha = .35f), Offset(slot * i + (slot - w) / 2, size.height - h), Size(w, h), CornerRadius(minOf(w / 3, 5.dp.toPx())))
        }
    }
    Row(Modifier.fillMaxWidth().padding(top = 4.dp)) {
        if (list.size <= 6) list.forEach { Text(md(it.start), Modifier.weight(1f), fontSize = 11.sp, color = P.sub, textAlign = TextAlign.Center, maxLines = 1) }
        else { Text(md(list.first().start), fontSize = 11.sp, color = P.sub); Spacer(Modifier.weight(1f)); Text(md(list.last().start), fontSize = 11.sp, color = P.sub) }
    }
}

/** 近 90 天的体温。隔了 5 天以上没量的不连线，免得看着像一直在量 */
@Composable
private fun TempCurve(t: List<PeriodLog.Temp>) {
    val ink = P.pink; val grid = P.line
    val hi = t.maxOf { it.value }; val lo = t.minOf { it.value }
    val from = t.first().day; val days = ChronoUnit.DAYS.between(from, t.last().day).coerceAtLeast(1)
    val say = tr("基础体温") + tr("：") + t.joinToString(tr("，")) { it.day.toString() + " " + PeriodLog.tempText(it.value) }
    Text(tr("最高 {0} · 最低 {1}", PeriodLog.tempText(hi), PeriodLog.tempText(lo)), fontSize = 12.sp, color = P.sub)
    Canvas(Modifier.fillMaxWidth().height(130.dp).padding(vertical = 8.dp).semantics { contentDescription = say }) {
        val r = 3.dp.toPx(); val span = (hi - lo).coerceAtLeast(.2)
        fun at(p: PeriodLog.Temp) = Offset(r + (size.width - 2 * r) * ChronoUnit.DAYS.between(from, p.day) / days,
            (r + (size.height - 2 * r) * (hi - p.value) / span).toFloat())
        for (y in listOf(r, size.height - r)) drawLine(grid, Offset(0f, y), Offset(size.width, y), 1.dp.toPx())
        t.zipWithNext { a, b -> if (ChronoUnit.DAYS.between(a.day, b.day) <= 5) drawLine(ink.copy(alpha = .7f), at(a), at(b), 2.dp.toPx(), StrokeCap.Round) }
        t.forEach { drawCircle(ink, r, at(it)) }
    }
    Row(Modifier.fillMaxWidth()) { Text(md(from), fontSize = 11.sp, color = P.sub); Spacer(Modifier.weight(1f)); Text(md(t.last().day), fontSize = 11.sp, color = P.sub) }
}

// ---------------- 给医生看的记录 ----------------

@Composable
fun PeriodDoctorPage() {
    val ctx = LocalContext.current
    val scope = rememberCoroutineScope()
    var months by rememberSaveable { mutableIntStateOf(3) }
    /** 勾了哪几样，一样一个字母，转屏、去选文件夹再回来都还在 */
    var picked by rememberSaveable { mutableStateOf("cfst") }
    var busy by remember { mutableStateOf(false) }
    fun lines(): List<PeriodReport.Line> = PeriodReport.build(Store.priv, Time.today(), months,
        PeriodReport.Pick('c' in picked, 'f' in picked, 's' in picked, 'm' in picked, 't' in picked, 'n' in picked))
    // 选完位置回来，这一页可能正好又锁上了，所以写文件不跟着页面取消
    fun work(job: suspend () -> Unit) {
        if (busy) return
        busy = true
        scope.launch(start = CoroutineStart.UNDISPATCHED) { withContext(NonCancellable) { try { job() } finally { busy = false } } }
    }
    val saver = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/pdf")) { uri ->
        if (uri != null) work {
            val l = lines()
            val ok = withContext(Dispatchers.IO) {
                runCatching { ctx.contentResolver.openOutputStream(uri)!!.use { PeriodPdf.write(l, it) } }.isSuccess
                    .also { if (!it) runCatching { DocumentsContract.deleteDocument(ctx.contentResolver, uri) } }
            }
            MdToasts.show(if (ok) tr("已保存") else tr("没存上，看看手机空间够不够"))
        }
    }
    DisposableEffect(Unit) { onDispose { runCatching { PeriodPdf.clean(ctx) } } }
    PageScaffold(tr("给医生看的记录")) {
        SectionTitle(tr("写最近多久的"))
        MCard { HRow { listOf(3, 6, 12).forEach { n -> Pill(tr("{0} 个月", n), months == n) { months = n } } } }
        SectionTitle(tr("写哪些"))
        MCard(padding = 12.dp) {
            listOf("c" to tr("每次经期的日期和天数"), "f" to tr("流量和痛感"), "s" to tr("身体"), "t" to tr("基础体温"), "m" to tr("心情"), "n" to tr("备注")).forEachIndexed { i, (k, name) ->
                if (i > 0) Divider()
                ToggleRow(name, checked = k in picked) { on -> picked = if (on) picked + k else picked.replace(k, "") }
            }
        }
        Gap(14.dp)
        val ready = picked.isNotEmpty() && !busy
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            GhostButton(tr("分享"), Modifier.weight(1f), enabled = ready, icon = Ic.Share) {
                work {
                    val l = lines()
                    val i = withContext(Dispatchers.IO) { runCatching { PeriodPdf.shareIntent(ctx, l, Time.today()) }.getOrNull() }
                    if (i == null || runCatching { ctx.startActivity(i) }.isFailure) MdToasts.show(tr("没做出来，看看手机空间够不够"))
                }
            }
            PrimaryButton(tr("保存到手机"), Modifier.weight(1f), enabled = ready) {
                runCatching { saver.launch(PeriodPdf.name(Time.today())) }.onFailure { MdToasts.show(tr("手机上没有能选位置的文件管理器")) }
            }
        }
        Gap(12.dp)
        Text(tr("做成一份 A4 的 PDF，只把你记过的列出来，不下结论，也不写你的名字。发出去以后由对方保管，发之前看看要不要给。"), fontSize = 12.sp, color = P.sub)
    }
}
