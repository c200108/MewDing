package com.mengding.app.ui

import android.graphics.Bitmap
import android.os.SystemClock
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.CompositingStrategy
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.nativeCanvas
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.res.ResourcesCompat
import com.mengding.app.R
import com.mengding.app.pet.TravelBell
import com.mengding.app.unity.UnityHost
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** 一次换场景要记着的东西 */
private class TravelShow(val trip: UnityHost.Trip) {
    val beat = TravelBeat(trip.door)
    var snap: Bitmap? = null
}

/** 新场景报「画好了」以后再等一下，让那一帧真的送到屏幕上 */
private const val SETTLE_MS = 60L

/**
 * 换场景（进屋、出屋、走光圈、世界地图传送）。没有加载页：把眼前这一帧定住，宠物头顶冒出一只猫耳朵的小铃铛「叮」一声，
 * 新场景画好以后，从铃铛那里推开一圈猫头形的波纹，圈里就是新地方，最后地名停一下。
 * 盖在 Unity 画面上面，形状都在 [TravelPainter] 里现画；定住以后才告诉 Unity 可以卸旧场景（travel_go）。
 */
@Composable
fun TravelOverlay(modifier: Modifier = Modifier) {
    val ctx = LocalContext.current
    val trip = UnityHost.trip
    var show by remember { mutableStateOf<TravelShow?>(null) }
    LaunchedEffect(trip?.startedAt) { if (trip != null) show = TravelShow(trip) }
    LaunchedEffect(Unit) { withContext(Dispatchers.Default) { TravelBell.prepare() } }
    val s = show ?: return
    val painter = remember { TravelPainter(
        // 地名像素字只有中文字形，英文用系统字体
        if (com.mengding.app.AppLang.current == com.mengding.app.AppLang.EN) null
        else runCatching { ResourcesCompat.getFont(ctx, R.font.places_pixel) }.getOrNull()) }
    var frame by remember { mutableIntStateOf(0) }
    LaunchedEffect(s) {
        launch {
            s.snap = UnityHost.freeze()
            // 拍不到这一帧（个别手机）：猫头形的口子收拢成深色，盖满了再换
            if (s.snap == null) { s.beat.shut(); while (!s.beat.closed) withFrameNanos { } }
            repeat(2) { withFrameNanos { } }   // 定住的画面确实上屏了，底下才可以换
            UnityHost.travelGo()
        }
        var last = withFrameNanos { it }; var rung = -1
        while (true) {
            val now = withFrameNanos { it }
            val live = UnityHost.trip?.takeIf { it.startedAt == s.trip.startedAt }
            val arrived = live == null || (live.arrivedAt != 0L && SystemClock.uptimeMillis() - live.arrivedAt >= SETTLE_MS)
            val more = s.beat.step((now - last) / 1e9f, arrived); last = now
            if (!s.beat.opening && s.beat.ring > rung) { rung = s.beat.ring; TravelBell.ring(ctx, if (rung == 0) 1f else .5f) }
            if (s.beat.opened) { UnityHost.clearTrip(s.trip.startedAt); s.snap = null }
            frame++
            if (!more) break
        }
        show = null
    }
    Box(modifier) {
        Canvas(Modifier.fillMaxSize().graphicsLayer { compositingStrategy = CompositingStrategy.Offscreen }) {
            if (frame < 0) return@Canvas   // 读一下 frame：每走一步只重画这一层，不重新组合
            val grid = TravelGrid(size.width.toInt(), size.height.toInt()); val at = s.trip.head
            val (x, y) = grid.spot(at?.x, at?.y, at?.h ?: 0f)
            painter.draw(drawContext.canvas.nativeCanvas, grid, s.beat, s.snap, x, y, s.trip.title, UnityHost.expanded)
        }
        // 换的时候吃掉点击，免得点到底下的场景；波纹推满就放开
        if (trip != null) Box(Modifier.matchParentSize().pointerInput(Unit) { detectTapGestures { } })
    }
}

/** 传送提示（扣了萌点 / 萌点不够），在场景底部弹 1.8 秒 */
@Composable
fun TravelNotice(modifier: Modifier = Modifier) {
    val n = UnityHost.travelNotice
    var show by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(n) { val v = n ?: return@LaunchedEffect; show = v.first; delay(1800); if (UnityHost.travelNotice == v) show = null }
    val s = show ?: return
    Box(modifier, contentAlignment = Alignment.BottomCenter) {
        Text(s, Modifier.padding(bottom = 56.dp).clip(RoundedCornerShape(16.dp)).background(Color(0xE62A2233))
            .padding(horizontal = 14.dp, vertical = 7.dp), color = Color.White, fontSize = 13.sp)
    }
}
