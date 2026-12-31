package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.positionChange
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay
import kotlin.math.hypot

/**
 * 首页特殊场景的 360° 遥控杆（4.0.22，我的 → 界面主题 → 特殊场景 → 开启遥控杆）。
 * 样子跟着界面风格走，画法在 [JoystickArt]。
 * 按住拖动：圆钮跟着手指的方向走，把方向向量 x 右、y 上、长度 0~1 每 50 毫秒发给 Unity（[JoystickMath.vector]），
 * 松手 / 手势被取消 / 离开页面都发一次 0。摇杆自己吃掉这根手指的事件：不会触发点击走路、不会滚动首页；
 * 另一根手指落在场景别处照样交给 Unity（拖地图、双指缩放）。
 * enabled = false（没有宠物出门）：画成灰的，按下只调用 onDisabledPress（提示去带宠物出门）。
 */
@Composable
fun Joystick(
    modifier: Modifier = Modifier,
    size: Dp = 104.dp,
    enabled: Boolean = true,
    onDisabledPress: () -> Unit = {},
    send: (Float, Float) -> Unit,
) {
    var vec by remember { mutableStateOf(Offset.Zero) }    // 发出去的向量，圆钮也照它画
    var held by remember { mutableStateOf(false) }
    val sendNow by rememberUpdatedState(send)
    val onDisabled by rememberUpdatedState(onDisabledPress)
    // 按住期间每 50 毫秒发一次当前方向（Unity 那边收不到就会停，所以停着不动也要一直发）
    LaunchedEffect(held) {
        if (!held) return@LaunchedEffect
        while (true) { sendNow(vec.x, vec.y); delay(50) }
    }
    DisposableEffect(Unit) { onDispose { if (held) sendNow(0f, 0f) } }
    val kind = Md.kind; val mint = P.mint
    val radius = with(LocalDensity.current) { size.toPx() } / 2f
    val art = remember(kind, mint, radius) { JoystickArt(kind, mint, radius) }
    Canvas(
        modifier.size(size)
            .semantics { contentDescription = if (enabled) tr("遥控杆：按住拖动让宠物行走") else tr("遥控杆：先带一只宠物出门") }
            .pointerInput(enabled) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    down.consume()
                    if (!enabled) { onDisabled(); return@awaitEachGesture }
                    val r = this.size.width / 2f
                    val c = Offset(r, this.size.height / 2f)
                    fun update(p: Offset) {
                        vec = JoystickMath.knobAndVector(p - c, r * .62f).second
                    }
                    update(down.position); held = true
                    try {
                        while (true) {
                            val ev = awaitPointerEvent()
                            val ch = ev.changes.firstOrNull { it.id == down.id } ?: break
                            if (!ch.pressed) break
                            if (ch.positionChange() != Offset.Zero) update(ch.position)
                            ch.consume()
                        }
                    } finally {
                        // 松手、被取消（比如来电、切后台）都停
                        held = false; vec = Offset.Zero
                        sendNow(0f, 0f)
                    }
                }
            },
    ) {
        art.draw(this, vec, enabled)
    }
}

/** 摇杆的纯计算（单元测试见 JoystickMathTest） */
object JoystickMath {
    /** 上、右、下、左（y 向上，和发给 Unity 的向量一致） */
    val DIRS = listOf(Offset(0f, 1f), Offset(1f, 0f), Offset(0f, -1f), Offset(-1f, 0f))

    /** 第 i 个方向的箭头亮不亮：推得够远、方向差不多；斜着推时相邻两个一起亮 */
    fun lit(v: Offset, i: Int): Boolean {
        val len = hypot(v.x, v.y)
        return len > .25f && (v.x * DIRS[i].x + v.y * DIRS[i].y) / len > .55f
    }

    /**
     * d = 手指相对底座中心的位移（像素，y 向下），maxR = 圆钮最远能走的半径。
     * 返回（圆钮位移，发给 Unity 的向量：x 右、y 上，长度 0~1，超过 maxR 按 1 算）。
     */
    fun knobAndVector(d: Offset, maxR: Float): Pair<Offset, Offset> {
        if (maxR <= 0f || d.x.isNaN() || d.y.isNaN()) return Offset.Zero to Offset.Zero
        val len = hypot(d.x, d.y)
        val k = if (len > maxR) d * (maxR / len) else d
        return k to Offset(k.x / maxR + 0f, -k.y / maxR + 0f)   // + 0f：把 -0.0 变成 0.0
    }
}
