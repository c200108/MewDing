package com.mengding.app.ui

import android.view.accessibility.AccessibilityManager
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.platform.LocalContext

/** 首页场景底下的地点名字什么时候露面（纯计算，单测覆盖）。普通场景和 HD 场景同一套 */
object PlaceTag {
    /** 没人动它时露面多久 */
    const val STAY = 3000L
    /** 淡入淡出；系统关了动画时 Compose 会直接跳到头 */
    const val FADE = 200

    /** 手指在场景上做了什么：MOVING 正在拖或缩放；TAP 松手了，名字重新露面；NONE 和场景无关（在滚首页） */
    enum class Use { NONE, MOVING, TAP }

    /** 还能露面多久；null = 先不藏 */
    fun stay(reader: Boolean, pressed: Boolean, mapOpen: Boolean, moving: Boolean, covered: Boolean): Long? =
        if (reader || pressed || mapOpen || moving || covered) null else STAY

    /** 松手（cancelled = 手势被首页滚动抢走了）时算什么 */
    fun end(how: DragIntent, cancelled: Boolean): Use = when {
        how == DragIntent.Camera -> Use.TAP
        how == DragIntent.Scroll || cancelled -> Use.NONE
        else -> Use.TAP
    }
}

/** 读屏（TalkBack 的触摸浏览）开着没有，开关时跟着变 */
@Composable
fun screenReaderOn(): Boolean {
    val ctx = LocalContext.current
    val am = remember(ctx) { ctx.getSystemService(AccessibilityManager::class.java) }
    var on by remember(am) { mutableStateOf(am?.isTouchExplorationEnabled == true) }
    DisposableEffect(am) {
        val l = AccessibilityManager.TouchExplorationStateChangeListener { on = it }
        am?.addTouchExplorationStateChangeListener(l)
        on = am?.isTouchExplorationEnabled == true
        onDispose { am?.removeTouchExplorationStateChangeListener(l) }
    }
    return on
}
