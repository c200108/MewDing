package com.mengding.app.ui

import com.mengding.app.logic.tr

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.FilterQuality
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.mengding.app.logic.Places
import com.mengding.app.unity.UnityHost
import kotlin.math.roundToInt

/**
 * 4.0.24 小地图的换算（纯计算，单测覆盖）：Unity 给的 uv 是 0~1、左下原点；画布是左上原点。
 * 盒子大小：缩略图按比例放进 maxW × maxH（dp），宽景（小镇 3.4:1）不会挤成一条。
 */
object MiniMapMath {
    /** 缩略图（像素 w × h）放进 maxW × maxH 后的显示大小 */
    fun fit(w: Int, h: Int, maxW: Float, maxH: Float): Pair<Float, Float> {
        if (w <= 0 || h <= 0) return 0f to 0f
        val k = minOf(maxW / w, maxH / h)
        return w * k to h * k
    }

    /** uv → 画布坐标；夹在盒子里（宠物走到边上点也不画出框），uv < 0（宠物没出门）返回 null */
    fun toCanvas(u: Float, v: Float, boxW: Float, boxH: Float, clamp: Boolean = true): Offset? {
        if (u.isNaN() || v.isNaN() || u < -0.5f || v < -0.5f) return null
        val x = u * boxW; val y = (1f - v) * boxH
        return if (clamp) Offset(x.coerceIn(0f, boxW), y.coerceIn(0f, boxH)) else Offset(x, y)
    }

    /** 镜头框四个角（state[2..9]）→ 画布上的闭合折线；不夹紧（框可以部分出图，画布本身会裁掉） */
    fun viewQuad(state: FloatArray, boxW: Float, boxH: Float): List<Offset>? {
        if (state.size < 10) return null
        return (0 until 4).map { i -> toCanvas(state[2 + i * 2], state[3 + i * 2], boxW, boxH, clamp = false) ?: return null }
    }

    /** 大地图只露出一块：盒子 w × h，整张图放大成 artW × artH，它的左上角在盒子里的 (x, y)（都不大于 0） */
    data class Pane(val w: Float, val h: Float, val artW: Float, val artH: Float, val x: Float, val y: Float) {
        /** uv → 盒子里的坐标（可能在盒子外面） */
        fun at(u: Float, v: Float): Offset? = toCanvas(u, v, artW, artH, clamp = false)?.let { Offset(it.x + x, it.y + y) }
        /** 盒子里的坐标 → uv（at 反过来）；点在图外面的夹到边上 */
        fun uv(p: Offset): Pair<Float, Float> = ((p.x - x) / artW).coerceIn(0f, 1f) to (1f - (p.y - y) / artH).coerceIn(0f, 1f)
        /** 夹在盒子里，离边至少 pad */
        fun pin(p: Offset, pad: Float) = Offset(p.x.coerceIn(pad, w - pad), p.y.coerceIn(pad, h - pad))
    }

    /** 整张图比「刚好放进盒子」大 zoom 倍，以 (u, v) 为中心露出一块，到了地图边上就贴着边，不露底 */
    fun pane(mapW: Int, mapH: Int, maxW: Float, maxH: Float, zoom: Float, u: Float, v: Float): Pane {
        val (fw, fh) = fit(mapW, mapH, maxW, maxH)
        val aw = fw * zoom; val ah = fh * zoom; val w = minOf(maxW, aw); val h = minOf(maxH, ah)
        return Pane(w, h, aw, ah, (w / 2 - u * aw).coerceIn(w - aw, 0f), (h / 2 - (1 - v) * ah).coerceIn(h - ah, 0f))
    }

    /** 小地图对准哪里：宠物；没带宠物出门就对准镜头中间；都没有就是地图正中 */
    fun focus(state: FloatArray?): Pair<Float, Float> = when {
        state == null || state.size < 10 -> .5f to .5f
        toCanvas(state[0], state[1], 1f, 1f) != null -> state[0] to state[1]
        else -> (0 until 4).map { state[2 + it * 2] }.average().toFloat() to (0 until 4).map { state[3 + it * 2] }.average().toFloat()
    }
}

/**
 * 特殊场景左上角的小地图：缩略图 + 光圈（去别的大地图是金色圈，房门是青色圈）+ 主要建筑（小方块）+ 镜头框（白框）+ 宠物（粉点）。
 * 大地图只露出宠物附近的一块，点一下展开成整张；展开以后点哪里，镜头就过去看哪里（宠物不动），右上角收起。
 * 屋子里地方小，一直是整张，点了没反应。放在铺满场景的 Box 里用：看别处时的「回到宠物」按钮画在场景下方。
 */
@Composable
fun SceneMiniMap(modifier: Modifier = Modifier, maxW: Dp = 132.dp, maxH: Dp = 92.dp) {
    val mm = UnityHost.miniMap ?: return
    val state = UnityHost.miniMapState
    val large = Places.isOutdoor(mm.scene)
    var whole by remember(mm.scene) { mutableStateOf(false) }
    val near = large && !whole; val k = if (large && whole) WHOLE else 1f
    val (u, v) = MiniMapMath.focus(state)
    val pane = MiniMapMath.pane(mm.w, mm.h, maxW.value * k, maxH.value * k, if (near) NEAR else 1f, u, v)
    if (pane.w <= 0f) return
    val shown = rememberUpdatedState(pane)
    Row(modifier) {
    Canvas(Modifier.size(pane.w.dp, pane.h.dp).clip(RoundedCornerShape(10.dp)).background(Color(0xFF2A3A2E))
        .border(2.dp, Color(0xE6FFFFFF), RoundedCornerShape(10.dp))
        .semantics { contentDescription = if (!large) tr("小地图") else if (whole) tr("小地图，点哪里就看哪里") else tr("小地图，点一下看整张") }
        .pointerInput(large) { detectTapGestures { p ->
            if (large && whole) shown.value.uv(Offset(p.x / density, p.y / density)).let { (a, b) -> UnityHost.lookAt(a, b) } else if (large) whole = true
        } }) {   // 点在小地图上不能漏到后面的场景里去
        // 换算成屏幕像素
        val p = MiniMapMath.Pane(size.width, size.height, pane.artW.dp.toPx(), pane.artH.dp.toPx(), pane.x.dp.toPx(), pane.y.dp.toPx())
        drawImage(mm.image, dstOffset = IntOffset(p.x.roundToInt(), p.y.roundToInt()), dstSize = IntSize(p.artW.roundToInt(), p.artH.roundToInt()), filterQuality = FilterQuality.Low)
        mm.marks.forEach { (mu, mv, kind) ->
            val at = p.at(mu, mv) ?: return@forEach
            when (kind) {
                "b" -> {
                    val s = 3.dp.toPx()
                    drawRect(Color(0xFF6B3E26), Offset(at.x - s, at.y - s), Size(s * 2, s * 2))
                    drawRect(Color(0xFFFFE9A8), Offset(at.x - s, at.y - s), Size(s * 2, s * 2), style = Stroke(1.dp.toPx()))
                }
                // 去别的大地图的光圈：露不出来时贴在那一边的框上，看得出往哪走
                "g" -> {
                    val q = p.pin(at, 7.dp.toPx())
                    drawCircle(Color(0xFF4A2D1C), 5.5.dp.toPx(), q)
                    drawCircle(Color(0xFFF7BD45), 4.dp.toPx(), q, style = Stroke(2.dp.toPx()))
                }
                else -> drawCircle(Color(0xFF7AF7FF), (if (large) 3.dp else 4.5.dp).toPx(), at, style = Stroke((if (large) 1.5.dp else 2.dp).toPx()))
            }
        }
        if (state == null) return@Canvas
        MiniMapMath.viewQuad(state, p.artW, p.artH)?.let { q ->
            val path = Path().apply { moveTo(q[0].x + p.x, q[0].y + p.y); q.drop(1).forEach { lineTo(it.x + p.x, it.y + p.y) }; close() }
            drawPath(path, Color(0xF2FFFFFF), style = Stroke(1.5.dp.toPx()))
        }
        p.at(state[0], state[1])?.let { at ->
            val q = p.pin(at, 0f)
            drawCircle(Color.White, 4.5.dp.toPx(), q)
            drawCircle(Color(0xFFFF6FA0), 3.dp.toPx(), q)
        }
    }
    // 收起按钮放在图外面的右上角：地图角上也有能看的地方（猫神殿），不盖住
    if (large && whole) Box(Modifier.size(40.dp).clickable { whole = false }.semantics { contentDescription = tr("收起小地图") },
        contentAlignment = Alignment.Center) {
        Box(Modifier.size(26.dp).then(if (Md.kind == MdKind.PIXEL) Modifier.clip(PxNotch).pxPaper() else Modifier.stageTag(13.dp, night = false, accent = false)), contentAlignment = Alignment.Center) {
            MdIcon(Ic.Close, null, Modifier.size(14.dp), PxInk)
        }
    }
    }
    UnityHost.look?.let { near ->
        // 竖屏窄：抬高一点，不和左下角的遥控杆、右下角的「收起」挤在一排
        val narrow = LocalConfiguration.current.screenWidthDp < 480
        Column(Modifier.fillMaxSize().padding(bottom = if (narrow) 146.dp else 14.dp), Arrangement.spacedBy(6.dp, Alignment.Bottom), Alignment.CenterHorizontally) {
            Places[near]?.let {
                Text(tr("正在看{0}附近", it.title), Modifier.then(if (Md.kind == MdKind.PIXEL) Modifier.clip(PxNotch).pxPaper() else Modifier.stageTag(10.dp, night = false, accent = false))
                    .padding(horizontal = 10.dp, vertical = 4.dp), fontSize = 12.sp, color = PxInk)
            }
            MdButton({ UnityHost.lookBack() }) { Text(tr("回到宠物")) }
        }
    }
}

/** 大地图平时放大多少倍、展开后盒子大多少倍 */
private const val NEAR = 2.4f
private const val WHOLE = 2.1f
