package com.mengding.app.unity

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.delay
import kotlinx.coroutines.withTimeoutOrNull

/**
 * 欢迎页放完、首页露出来并画上屏，再启动立体场景。
 * 首页在欢迎页底下就开始画了，但欢迎页淡出、首页露出来时显卡还要新建几个程序；场景这时候在加载的话要排队，漫画风会冻住十几秒。
 * 画上屏的信号可能一直不来（锁屏、退到后台、被别的页面盖住），所以欢迎页放完以后最多等 [WAIT]，到点照样启动。
 * 等的途中离开首页，这次就作废；回到首页时重新来一遍。启动过的（Unity 只有一份）不再等。
 */
object SceneStart {
    const val WAIT = 8000L
    const val FRAMES = 3

    /** 欢迎页还在放。只有冷启动时放一次，点掉、放完、图解不出来都会变成 false */
    var welcoming by mutableStateOf(true)

    /** 场景第一次露出画面了（或者等太久不等了）。这之前首页别放自己会动的东西，跟它抢显卡会卡住 */
    var shown by mutableStateOf(false)

    /** 启动以后最多让首页安静这么久 */
    const val QUIET = 30_000L


    /** 返回就表示可以启动了；welcome = 等欢迎页放完；frame = 等下一帧真正上屏 */
    suspend fun await(started: Boolean, wait: Long = WAIT, welcome: suspend () -> Unit = {}, frame: suspend () -> Unit) {
        if (started) return
        welcome()
        try { withTimeoutOrNull(wait) { repeat(FRAMES) { frame() } } }
        catch (e: CancellationException) { throw e }   // 离开首页了，别启动
        catch (_: Exception) {}                        // 信号本身出错：不等了，照常启动
    }

    /** 场景就绪后最多再等这么久就揭开底色 */
    const val COVER = 5000L

    /**
     * 什么时候揭开盖在场景上的底色：先等 [least]，再等到取的小样里真有画面，最多等 [most]。
     * 就绪只说明 Unity 那边画好了；切走又切回时画面是新挂的，第一帧送到之前是黑的。peek 返回小样，取不到返回 null
     */
    suspend fun awaitPicture(least: Long = 350, most: Long = COVER, every: Long = 80, peek: suspend () -> IntArray?) {
        delay(least)
        try { withTimeoutOrNull(most) { while (!painted(peek())) delay(every) } }
        catch (e: CancellationException) { throw e }
        catch (_: Exception) {}
    }

    /** 小样里有没有画面。没画过的是纯黑；夜里的场景再暗，总有几处灯光、月光比这亮 */
    fun painted(px: IntArray?): Boolean = px != null && px.count { maxOf(it shr 16 and 255, it shr 8 and 255, it and 255) > 12 } * 50 >= px.size.coerceAtLeast(1)
}
