package com.mengding.app.ui

import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.FloatState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.repeatOnLifecycle
import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet
import com.mengding.app.logic.PetSim
import com.mengding.app.logic.Time
import com.mengding.app.logic.tr
import kotlinx.coroutines.delay
import kotlin.math.abs
import kotlin.math.roundToInt

/** 每小时变化写成「−6」「+12」「−4.2」；几乎不变返回 null */
fun rateNumber(r: Double): String? {
    val t = (r * 10).roundToInt()
    if (t == 0) return null
    val a = abs(t)
    return (if (t < 0) "−" else "+") + if (a % 10 == 0) "${a / 10}" else "${a / 10}.${a % 10}"
}

/** 体力、饱食、水分三条：横排一行，或给了 stackGap 就竖着排。名字旁边写着每小时的变化。still：花纹先不流动 */
@Composable
fun PetStatBars(cfg: ConfigState, p: Pet, stackGap: Dp? = null, still: Boolean = false) {
    val r = PetSim.rates(cfg, p, Time.now())
    var shown by remember { mutableStateOf(false) }
    val flow = rememberFlow(shown && !still && (r.stamina != 0.0 || r.satiety != 0.0 || r.hydration != 0.0))
    val mod = Modifier.onGloballyPositioned { shown = !it.boundsInWindow().isEmpty }
    val c = P
    if (stackGap == null) Row(mod.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        PetStat(p.id, tr("体力"), p.stamina, c.mint, r.stamina, flow, Modifier.weight(1f))
        PetStat(p.id, tr("饱食"), p.satiety, c.gold, r.satiety, flow, Modifier.weight(1f))
        PetStat(p.id, tr("水分"), p.hydration, c.blue, r.hydration, flow, Modifier.weight(1f))
    } else Column(mod, verticalArrangement = Arrangement.spacedBy(stackGap)) {
        PetStat(p.id, tr("体力"), p.stamina, c.mint, r.stamina, flow)
        PetStat(p.id, tr("饱食"), p.satiety, c.gold, r.satiety, flow)
        PetStat(p.id, tr("水分"), p.hydration, c.blue, r.hydration, flow)
    }
}

/**
 * 条里花纹的时钟（毫秒，168 秒绕一圈），只在画的时候读，不会让页面重组。
 * 看不见、切到后台、省电模式、系统关了动画时停住。约 30 帧；几处同时在画也对齐在同一帧上。
 */
@Composable
private fun rememberFlow(run: Boolean): FloatState {
    val ctx = LocalContext.current
    val phase = remember { mutableFloatStateOf(0f) }
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    LaunchedEffect(run, lifecycle) {
        if (!run) return@LaunchedEffect
        val power = ctx.getSystemService(PowerManager::class.java)
        lifecycle.repeatOnLifecycle(Lifecycle.State.STARTED) {
            while (true) {
                val still = power?.isPowerSaveMode == true ||
                    Settings.Global.getFloat(ctx.contentResolver, Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f
                if (still) { delay(3000); continue }
                // 每 3 秒重看一次系统开关
                val end = System.nanoTime() + 3_000_000_000L
                while (System.nanoTime() < end) {
                    val t = withFrameNanos { it } / 1_000_000
                    phase.floatValue = (t % StatBarArt.LAP).toFloat()
                    delay(33 - t % 33 - 4L.coerceAtMost(32 - t % 33))
                }
            }
        }
    }
    return phase
}

@Composable
private fun PetStat(petId: String, label: String, value: Float, color: Color, rate: Double, flow: FloatState, modifier: Modifier = Modifier) {
    // 刚喂过：名字旁边先写「+10」，过一会儿再写回速度
    var gain by remember(petId) { mutableIntStateOf(0) }
    val last = remember(petId) { floatArrayOf(value) }
    LaunchedEffect(petId, value) {
        val d = (value - last[0]).roundToInt(); last[0] = value
        if (d >= 1) gain += d
    }
    LaunchedEffect(petId, gain) { if (gain > 0) { delay(1600); gain = 0 } }
    val num = rateNumber(rate)
    val text = if (gain > 0) "+$gain" else num?.let { tr("{0}/时", it) } ?: tr("不变")
    val say = if (gain > 0) tr("刚增加 {0}", gain) else tr("每小时变化 {0}", num ?: "0")
    Column(modifier) {
        // 名字、数值一定完整；中间的速度放不下就不写（大字号、英文时），读屏照样能听到
        Layout({
            Text(label, fontSize = 12.sp, lineHeight = 16.sp, color = P.sub, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text("${value.toInt()}", fontSize = 13.sp, lineHeight = 16.sp, color = P.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
            Text(text, Modifier.clearAndSetSemantics {}, fontSize = 9.sp, lineHeight = 16.sp, color = if (gain > 0) P.mintDeep else P.sub, maxLines = 1, softWrap = false)
        }, Modifier.fillMaxWidth()) { m, c ->
            val any = Constraints()
            val v = m[1].measure(any)
            val gap = 4.dp.roundToPx()
            val name = m[0].measure(Constraints(maxWidth = (c.maxWidth - v.width - gap).coerceAtLeast(0)))
            val rateText = m[2].measure(any)
            val h = maxOf(name.height, v.height)
            layout(c.maxWidth, h) {
                name.placeRelative(0, (h - name.height) / 2)
                v.placeRelative(c.maxWidth - v.width, (h - v.height) / 2)
                if (name.width + rateText.width + gap * 2 <= c.maxWidth - v.width) rateText.placeRelative(name.width + gap, (h - rateText.height) / 2)
            }
        }
        Spacer(Modifier.height(if (Md.kind == MdKind.LINE) 2.dp else 4.dp))
        FlowBar(value, color, say, if (gain > 0) 1 else if (num == null) 0 else if (rate > 0) 1 else -1, flow)
    }
}

/** 条本身：四种画法在 [StatBarArt]。花纹往左走是在掉，往右走是在涨；低于 30 变红 */
@Composable
private fun FlowBar(value: Float, color: Color, say: String, dir: Int, flow: FloatState) {
    val k = Md.kind
    val look = statLook(if (value < 30f) P.danger else color)
    Spacer(
        Modifier.fillMaxWidth().height(statBarHeight(k)).graphicsLayer()
            .drawWithCache {
                val paint = statBar(k, value, look, dir)
                onDrawBehind { paint(if (dir == 0) 0f else flow.floatValue) }
            }
            .clearAndSetSemantics { contentDescription = say },
    )
}

/** 数值条的颜色：体力、饱食、水分和喝水、播放进度这些条用同一套槽 */
@Composable
internal fun statLook(fill: Color): StatBarArt.Look {
    val k = Md.kind
    val dark = isSystemInDarkTheme()
    val p = P
    return StatBarArt.Look(
        fill = fill,
        ink = when (k) { MdKind.LINE -> penInk(); MdKind.PIXEL -> MdWoodDark; else -> mdOutline() },
        track = when (k) { MdKind.PIXEL -> Color(0xFFA9713F); MdKind.CREAM -> if (dark) p.line else Color(0xFFF0DFC6); else -> if (dark) p.line else Color.White },
        groove = when (k) { MdKind.PIXEL -> Color(0xFF241A17); else -> if (dark) Color(0xFF1F2926) else Color(0xFFD9BF9B) },
    )
}

internal fun statBarHeight(k: MdKind) = when (k) { MdKind.PIXEL -> 12.dp; MdKind.COMIC -> 11.dp; else -> 10.dp }
