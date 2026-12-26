package com.mengding.app.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mengding.app.data.Store
import com.mengding.app.logic.Focus
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import com.mengding.app.notify.FocusTimer

/** 首页「陪伴」→ 陪你专注：选多久，宠物安静待在旁边；切出去也接着算 */
@Composable
fun FocusPage() {
    val ctx = LocalContext.current
    val cfg by Store.config.collectAsState()
    val done by FocusTimer.finished.collectAsState()
    val run = cfg.focus
    val pet = PetSim.outing(cfg) ?: cfg.pets.firstOrNull()
    var minutes by rememberSaveable { mutableIntStateOf(Focus.DEFAULT) }
    var now by remember { mutableLongStateOf(Time.now()) }
    var quit by remember { mutableStateOf(false) }
    val owner = LocalLifecycleOwner.current
    LaunchedEffect(owner, run) {
        if (run != null) owner.lifecycle.repeatOnLifecycle(Lifecycle.State.RESUMED) {
            while (true) {
                now = Time.now()
                if (now >= run.endAt) { FocusTimer.settle(ctx); break }
                kotlinx.coroutines.delay((run.endAt - now) % 1000 + 1)
            }
        }
    }
    PageScaffold(tr("陪你专注")) {
        MCard {
            Column(Modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
                val d = done
                pet?.let { PetSprite(it.species, if (run == null && d != null) "energetic" else "idle", 150.dp, outfits = it.worn) }
                Gap(8.dp)
                if (run != null) {
                    val s = (Focus.left(run, now) + 999) / 1000
                    Text("%02d:%02d".format(s / 60, s % 60), fontSize = 44.sp, fontWeight = FontWeight.Bold, color = P.ink)
                    Text(tr("{0} 在旁边陪着你，切出去也接着算", pet?.name ?: tr("宠物")), fontSize = 13.sp, color = P.sub, textAlign = TextAlign.Center)
                    Gap(14.dp)
                    GhostButton(tr("先到这里")) { quit = true }
                } else {
                    if (d != null) {
                        Text(tr("专注完成，辛苦啦"), fontSize = 18.sp, fontWeight = FontWeight.Bold, color = P.ink)
                        Text(if (d.points > 0) tr("一起待了 {0} 分钟，萌点 +{1}", d.minutes, d.points) else tr("一起待了 {0} 分钟，起来活动一下吧", d.minutes),
                            fontSize = 13.sp, color = P.sub, textAlign = TextAlign.Center)
                        Gap(10.dp)
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        Focus.LENGTHS.forEach { m -> Pill(tr("{0} 分钟", m), minutes == m) { minutes = m } }
                    }
                    Gap(14.dp)
                    PrimaryButton(if (d == null) tr("开始专注") else tr("再来一次"), Modifier.fillMaxWidth()) { FocusTimer.start(ctx, minutes) }
                }
            }
        }
        Gap(12.dp)
        Text(tr("完整陪完一次得 {0} 萌点，每天前 {1} 次有，今天完成了 {2} 次。中途停下不会扣东西。", Focus.POINTS, Focus.DAILY, Focus.doneToday(cfg)), fontSize = 12.sp, color = P.sub)
    }
    if (quit) MdConfirm(tr("先到这里吗？"), tr("这次不算完成，也不会扣任何东西。"), tr("停下"), onDismiss = { quit = false }) { quit = false; FocusTimer.cancel(ctx) }
}
