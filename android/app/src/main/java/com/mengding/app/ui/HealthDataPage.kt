package com.mengding.app.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import com.mengding.app.data.Store
import com.mengding.app.logic.HealthData
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import java.time.LocalDate

/** 隐私与数据 → 健康数据共享：开关、今天的步数、可以记下来的睡眠 */
@Composable
fun HealthDataPage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    val on = cfg.settings.healthData
    var tick by remember { mutableIntStateOf(0) }
    var nights by remember { mutableStateOf<Map<LocalDate, HealthData.Span>?>(null) }
    var steps by remember { mutableStateOf<Long?>(null) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    fun set(v: Boolean) = Store.update { it.copy(settings = it.settings.copy(healthData = v)) }
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) { got ->
        if (got.values.any { it }) set(true) else MdToasts.show(tr("没有授权，可以在系统设置的「健康数据共享」里打开"))
        tick++
    }
    LaunchedEffect(on, tick) {
        nights = if (on) HealthData.sleeps(ctx) else null
        steps = if (on) HealthData.stepsToday(ctx) else null
    }
    PageScaffold(tr("健康数据共享")) {
        MCard {
            ToggleRow(tr("读取睡眠和步数"), if (HealthData.supported) tr("从系统的「健康数据共享」里读，只读不写，不上传") else tr("需要安卓 14 或更新的系统，这台手机用不了"),
                on && HealthData.supported, enabled = HealthData.supported) { v -> if (v) ask.launch(arrayOf(HealthData.SLEEP, HealthData.STEPS)) else set(false) }
            Text(tr("手表、手环或别的健康 App 要先把数据写进系统，这里才读得到。睡眠要你点了「记下来」才会变成记录，你自己记过的晚上不会被改。"), fontSize = 12.sp, color = P.sub)
        }
        if (!on || !HealthData.supported) return@PageScaffold
        Gap(14.dp)
        MCard {
            Text(tr("今天的步数"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text(if (!HealthData.granted(ctx, HealthData.STEPS)) tr("没有授权读取步数") else steps?.let { tr("{0} 步", it) } ?: tr("暂时读不到"), fontSize = 14.sp, color = P.sub)
        }
        Gap(14.dp)
        MCard {
            Text(tr("最近的睡眠"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            val list = nights?.let { HealthData.fillable(priv, it) }
            when {
                !HealthData.granted(ctx, HealthData.SLEEP) -> Text(tr("没有授权读取睡眠"), fontSize = 14.sp, color = P.sub)
                list == null -> Text(tr("暂时读不到"), fontSize = 14.sp, color = P.sub)
                list.isEmpty() -> Text(tr("没有新的睡眠可以记"), fontSize = 14.sp, color = P.sub)
                else -> list.forEach { (d, s) -> SleepOffer(d, s) }
            }
        }
    }
}

@Composable
private fun SleepOffer(d: LocalDate, s: HealthData.Span) = Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
    val ctx = LocalContext.current
    Column(Modifier.weight(1f)) {
        Text(if (d == Time.today().minusDays(1)) tr("昨晚") else tr("{0}月{1}日", d.monthValue, d.dayOfMonth), fontSize = 14.sp, color = P.ink)
        Text(tr("{0} 睡，{1} 醒", Time.hm(s.from), Time.hm(s.to)), fontSize = 13.sp, color = P.sub)
    }
    GhostButton(tr("记下来")) {
        Store.updatePrivate { HealthData.accept(it, d, s) }
        com.mengding.app.widget.Refresh.all(ctx)
        MdToasts.show(tr("记下了"))
    }
}

/** 首页睡觉卡片里：读到昨晚的睡眠、自己又没记过时，问一句要不要记 */
@Composable
fun HealthSleepHint() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val priv by Store.private.collectAsState()
    if (!cfg.settings.healthData || !HealthData.supported) return
    val night = Time.today().minusDays(1)
    if (priv.sleeps.any { it.day == night.toString() }) return
    var span by remember { mutableStateOf<HealthData.Span?>(null) }
    var tick by remember { mutableIntStateOf(0) }
    LifecycleResumeEffect(Unit) { tick++; onPauseOrDispose { } }
    LaunchedEffect(tick) { span = HealthData.sleeps(ctx)?.get(night) }
    span?.let { SleepOffer(night, it) }
}
