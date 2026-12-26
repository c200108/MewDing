package com.mengding.app.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.Breath
import com.mengding.app.logic.SootheSound
import com.mengding.app.logic.tr
import com.mengding.app.pet.SootheService

/** 首页「陪伴」→ 睡前陪伴：跟着圆圈慢慢呼吸，放一段环境声 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun SoothePage() {
    val ctx = LocalContext.current
    val on by SootheService.playing.collectAsState()
    var kind by rememberSaveable { mutableStateOf(on?.kind ?: SootheSound.Kind.RAIN) }
    var minutes by rememberSaveable { mutableIntStateOf(on?.minutes ?: 20) }
    PageScaffold(tr("睡前陪伴")) {
        MCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) { BreathCircle() }
        }
        Gap(14.dp)
        MCard {
            Text(tr("选一种声音"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Gap(8.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SootheSound.Kind.entries.forEach { k -> Pill(SootheService.nameOf(k), kind == k) { kind = k; if (on != null) SootheService.play(ctx, k, minutes) } }
            }
            Gap(12.dp)
            Text(tr("放多久"), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Gap(8.dp)
            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                listOf(10, 20, 30).forEach { m -> Pill(tr("{0} 分钟", m), minutes == m) { minutes = m; if (on != null) SootheService.play(ctx, kind, m) } }
            }
            Gap(14.dp)
            if (on == null) PrimaryButton(tr("开始播放"), Modifier.fillMaxWidth(), icon = Ic.Play) { SootheService.play(ctx, kind, minutes) }
            else GhostButton(tr("停止"), Modifier.fillMaxWidth(), icon = Ic.Stop) { SootheService.stop(ctx) }
            Gap(8.dp)
            Text(tr("锁屏也会接着放，最后一分钟慢慢变轻。"), fontSize = 12.sp, color = P.sub)
        }
    }
}

@Composable
private fun BreathCircle() {
    var ms by remember { mutableLongStateOf(0L) }
    LaunchedEffect(Unit) { val t0 = withFrameMillis { it }; while (true) withFrameMillis { ms = it - t0 } }
    // 圆每帧重画，文字一秒才变一次
    val step by remember { derivedStateOf { Breath.at(ms).let { it.step to it.left } } }
    val fill = P.mint
    val ring = P.mintDeep
    Box(Modifier.size(220.dp), contentAlignment = Alignment.Center) {
        Canvas(Modifier.size(220.dp)) {
            val r = size.minDimension / 2 * (0.5f + 0.45f * Breath.at(ms).size)
            drawCircle(fill.copy(alpha = .16f), r)
            drawCircle(fill.copy(alpha = .30f), r * .82f)
            drawCircle(ring.copy(alpha = .8f), r, style = Stroke(2.dp.toPx()))
        }
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Text(when (step.first) { Breath.Step.IN -> tr("慢慢吸气"); Breath.Step.HOLD -> tr("停一下"); Breath.Step.OUT -> tr("慢慢呼气") },
                fontSize = 17.sp, fontWeight = FontWeight.SemiBold, color = P.ink)
            Text("${step.second}", fontSize = 14.sp, color = P.sub)
        }
    }
}
