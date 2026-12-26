package com.mengding.app.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.PointerEventPass
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.input.pointer.util.VelocityTracker
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.launch

/** 左滑露出的一个按钮 */
class SwipeAction(val label: String, val icon: ImageVector, val color: Color, val onClick: () -> Unit)

/** 左滑的手感：纯计算，单测覆盖 */
object SwipeMath {
    /** 手指拖动后的位置：右边到头；左边过了头越拖越沉 */
    fun drag(from: Float, dx: Float, open: Float): Float {
        val k = if (from < -open) .28f else 1f
        return (from + dx * k).coerceIn(-open * 1.35f, 0f)
    }

    /** 松手停在哪：甩得快看方向，慢的看有没有过半 */
    fun settle(x: Float, velocity: Float, open: Float, fling: Float): Float = when {
        velocity < -fling -> -open
        velocity > fling -> 0f
        x < -open / 2 -> -open
        else -> 0f
    }
}

/** 一个列表里同一时间只开一张；点别处、滚动都收回 */
@Stable
class SwipeState {
    var openKey by mutableStateOf<String?>(null)
    internal var openBounds = Rect.Zero
    internal var origin = Offset.Zero
    fun close() { openKey = null }
}

/** 包在整页外面：点到打开那张以外的地方就收回，这一下只算收回，不会顺带点开别的东西 */
fun Modifier.swipeCloseOutside(s: SwipeState): Modifier = onGloballyPositioned { s.origin = it.positionInRoot() }.pointerInput(s) {
        awaitEachGesture {
            val down = awaitFirstDown(requireUnconsumed = false, pass = PointerEventPass.Initial)
            if (s.openKey == null || s.openBounds.contains(down.position + s.origin)) return@awaitEachGesture
            s.close()
            while (true) {
                val c = awaitPointerEvent(PointerEventPass.Initial).changes.firstOrNull { it.id == down.id } ?: break
                if (!c.pressed) { if ((c.position - down.position).getDistance() < viewConfiguration.touchSlop) c.consume(); break }
            }
        }
    }

/** 一行可以左滑：[content] 跟手往左移，右边跟着露出 [actions]。读屏直接在这一行上提供同样的操作 */
@Composable
fun SwipeRow(key: String, state: SwipeState, actions: List<SwipeAction>, modifier: Modifier = Modifier, content: @Composable () -> Unit) {
    val d = LocalDensity.current
    val gap = 8.dp; val each = 74.dp
    val open = with(d) { ((each + gap) * actions.size).toPx() }
    val fling = with(d) { 420.dp.toPx() }
    val x = remember(key) { Animatable(0f) }
    val scope = rememberCoroutineScope()
    val isOpen = state.openKey == key
    val showing by remember(key) { derivedStateOf { x.value < -.5f } }
    val nowOpen by rememberUpdatedState(open)
    val back = spring<Float>(dampingRatio = .82f, stiffness = Spring.StiffnessMediumLow)
    // 别的行打开、滚动、点别处：都从这里收回
    LaunchedEffect(isOpen, open) { x.animateTo(if (isOpen) -open else 0f, back) }
    Box(
        modifier.fillMaxWidth()
            .onGloballyPositioned { if (state.openKey == key) state.openBounds = it.boundsInRoot() }
            .semantics { customActions = actions.map { a -> CustomAccessibilityAction(a.label) { a.onClick(); true } } }
            .pointerInput(key) {
                val v = VelocityTracker()
                fun end(velocity: Float) {
                    val to = SwipeMath.settle(x.value, velocity, nowOpen, fling)
                    if (to < 0f) state.openKey = key else if (state.openKey == key) state.close()
                    scope.launch { x.animateTo(to, back, velocity) }
                }
                detectHorizontalDragGestures(
                    onDragStart = { v.resetTracking(); if (state.openKey != key) state.close() },
                    onDragEnd = { end(v.calculateVelocity().x) },
                    onDragCancel = { end(0f) },
                ) { c, dx ->
                    v.addPosition(c.uptimeMillis, c.position)
                    if (dx < 0 || x.value < 0f) c.consume()
                    scope.launch { x.snapTo(SwipeMath.drag(x.value, dx, nowOpen)) }
                }
            },
    ) {
        Box(Modifier.graphicsLayer { translationX = x.value }) { content() }
        if (showing) Row(
            Modifier.matchParentSize().graphicsLayer { translationX = open + x.value }.padding(vertical = 6.dp),
            horizontalArrangement = Arrangement.spacedBy(gap, Alignment.End),
        ) { actions.forEach { a -> SwipeButton(a, Modifier.width(each).fillMaxHeight()) { state.close(); a.onClick() } } }
    }
}

@Composable
private fun SwipeButton(a: SwipeAction, modifier: Modifier, onClick: () -> Unit) {
    val shape = mdShape(14.dp)
    Box(modifier.padding(end = 3.dp, bottom = 3.dp).mdPanel(shape, a.color).clip(shape).clickable(role = Role.Button, onClick = onClick), contentAlignment = Alignment.Center) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(a.icon, null, Modifier.size(20.dp), tint = Color.White)
            Spacer(Modifier.height(2.dp))
            Text(a.label, fontSize = 12.sp, lineHeight = 14.sp, fontWeight = FontWeight.Bold, color = Color.White,
                textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
        }
    }
}
