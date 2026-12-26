package com.mengding.app.ui

import android.os.PowerManager
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.shape.CutCornerShape
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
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

/** 体力、饱食、水分三条：横排一行，或给了 stackGap 就竖着排。占的高度和以前一样，只是条变粗、条里带速度 */
@Composable
fun PetStatBars(cfg: ConfigState, p: Pet, stackGap: Dp? = null) {
    val r = PetSim.rates(cfg, p, Time.now())
    var shown by remember { mutableStateOf(false) }
    val flow = rememberFlow(shown && (r.stamina != 0.0 || r.satiety != 0.0 || r.hydration != 0.0))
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
 * 条里光带走到哪了（0..1，2.4 秒一圈），只在画的时候读，不会让页面重组。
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
                    phase.floatValue = t % 2400 / 2400f
                    delay(33 - t % 33 - 4L.coerceAtMost(32 - t % 33))
                }
            }
        }
    }
    return phase
}

@Composable
private fun PetStat(petId: String, label: String, value: Float, color: Color, rate: Double, flow: FloatState, modifier: Modifier = Modifier) {
    // 刚喂过：条里先写「+10」，过一会儿再写回速度
    var gain by remember(petId) { mutableIntStateOf(0) }
    val last = remember(petId) { floatArrayOf(value) }
    LaunchedEffect(petId, value) {
        val d = (value - last[0]).roundToInt(); last[0] = value
        if (d >= 1) gain += d
    }
    LaunchedEffect(petId, gain) { if (gain > 0) { delay(1600); gain = 0 } }
    val density = LocalDensity.current
    val oldMeter = when (Md.kind) { MdKind.LINE -> 4.dp; MdKind.PIXEL -> 10.dp; MdKind.COMIC -> 11.dp; else -> 8.dp }
    // 以前：24sp 行高的字 + 4dp + 细条。总高照旧，字的行高收到 16sp，省下来的给条
    val total = with(density) { 24.sp.toDp() } + 4.dp + oldMeter
    val num = rateNumber(rate)
    val text = if (gain > 0) "+$gain" else num?.let { tr("{0}/时", it) } ?: tr("不变")
    val say = if (gain > 0) tr("刚增加 {0}", gain) else tr("每小时变化 {0}", num ?: "0")
    Column(modifier.height(total)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(label, fontSize = 12.sp, lineHeight = 16.sp, color = P.sub, maxLines = 1)
            Spacer(Modifier.weight(1f))
            Text("${value.toInt()}", fontSize = 13.sp, lineHeight = 16.sp, color = P.ink, fontWeight = FontWeight.SemiBold, maxLines = 1)
        }
        Spacer(Modifier.height(if (Md.kind == MdKind.LINE) 2.dp else 4.dp))
        FlowBar(value, color, text, say, if (gain > 0) 1 else if (num == null) 0 else if (rate > 0) 1 else -1, flow)
    }
}

/** 粗条：四种风格各自的底和描边，里面一道道斜光慢慢流，往左是在掉，往右是在涨 */
@Composable
private fun FlowBar(value: Float, color: Color, text: String, say: String, dir: Int, flow: FloatState) {
    val k = Md.kind
    val dark = isSystemInDarkTheme()
    val p = P
    val fill = if (value < 30f) p.danger else color
    val f = (value / 100f).coerceIn(0f, 1f)
    val shape: Shape = if (k == MdKind.PIXEL) CutCornerShape(2.dp) else RoundedCornerShape(50)
    val track = when (k) { MdKind.PIXEL -> MdNight; MdKind.CREAM -> if (dark) p.line else Color(0xFFF3E6D4); else -> p.line }
    val measurer = rememberTextMeasurer(4)
    val scale = LocalDensity.current.fontScale.coerceIn(.9f, 1.2f)
    val style = with(LocalDensity.current) {
        TextStyle(fontSize = (10.5f * scale).dp.toSp(), fontWeight = FontWeight.SemiBold, fontFamily = FontFamily.SansSerif)
    }
    // 字压在空的那截上用浅或深，压在彩色那截上一律用深色
    val onTrack = if (k == MdKind.PIXEL || dark) Color(0xFFF4EDE4) else Color(0xFF33282B)
    Spacer(
        Modifier.fillMaxWidth().height(14.dp).graphicsLayer().clip(shape).background(track)
            .drawWithCache {
                val words = measurer.measure(text, style, maxLines = 1, softWrap = false)
                val at = Offset((size.width - words.size.width) / 2, (size.height - words.size.height) / 2)
                val w = size.width * f
                val r = CornerRadius(size.height / 2)
                val px = 1.dp.toPx()
                val gap = 22 * px
                val lean = size.height * .47f
                // 一道光带：一块斜的平行四边形；像素风用两级台阶
                val band = Path().apply {
                    val b = 7 * px
                    if (k == MdKind.PIXEL) {
                        val h = size.height / 2
                        moveTo(3 * px, 0f); lineTo(3 * px + b, 0f); lineTo(3 * px + b, h); lineTo(b, h); lineTo(b, size.height)
                        lineTo(0f, size.height); lineTo(0f, h); lineTo(3 * px, h); close()
                    } else { moveTo(lean, 0f); lineTo(lean + b, 0f); lineTo(b, size.height); lineTo(0f, size.height); close() }
                }
                val shine = Color.White.copy(alpha = if (k == MdKind.COMIC) .42f else .34f)
                val under = lerp(fill, Color.Black, .16f)
                onDrawBehind {
                    if (w > 0f) clipRect(right = w) {
                        if (k == MdKind.PIXEL) drawRect(fill, size = Size(w, size.height))
                        else {
                            if (k == MdKind.CREAM) drawRoundRect(under, size = Size(w, size.height), cornerRadius = r)
                            drawRoundRect(fill, size = Size(w, if (k == MdKind.CREAM) size.height * .86f else size.height), cornerRadius = r)
                        }
                        if (dir != 0) {
                            var move = flow.floatValue * gap
                            if (k == MdKind.PIXEL) move = (move / (2 * px)).toInt() * 2 * px
                            var x = -gap + if (dir > 0) move else gap - move
                            while (x < w) { translate(left = x) { drawPath(band, shine) }; x += gap }
                        }
                        if (k == MdKind.CREAM && w > size.height)
                            drawRoundRect(Color.White.copy(alpha = .5f), Offset(5 * px, 2 * px), Size(w - 10 * px, 2.5f * px), CornerRadius(2 * px))
                        drawText(words, Color(0xFF33282B), at)
                    }
                    clipRect(left = w) { drawText(words, onTrack, at) }
                }
            }
            .then(when (k) {
                MdKind.COMIC -> Modifier.border(1.5.dp, mdOutline(), shape)
                MdKind.PIXEL -> Modifier.border(1.5.dp, MdWoodDark, shape)
                else -> Modifier
            })
            .clearAndSetSemantics { contentDescription = say },
    )
}
