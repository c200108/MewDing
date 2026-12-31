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

    /** 等画面等了这么久还没来：在底色上写一句，给个「重新加载」。照样接着等，画面来了自己揭开 */
    const val SLOW = 45_000L

    /** 头 5 秒看得勤；一直取不到样（不是黑，是手机不让取）也只等这么久 */
    const val EAGER = 5000L

    /** 取样时画面还没送到屏幕上 */
    val NOT_YET = IntArray(0)

    /**
     * 等到能揭开盖在场景上的底色：先等 [least]，再等到取的小样里真有画面。没有画面就一直等，不露黑底；离开首页时由外面取消。
     * 就绪只说明 Unity 那一帧算完了，手机忙的时候要过好几秒才送到屏幕上；切走又切回时画面是新挂的，第一帧送到之前也是黑的。
     * peek 返回小样，画面没到返回 [NOT_YET]，手机取不了样返回 null。5 秒后看得慢一些、也不那么挑：没画过的是纯黑，很暗的画面不是
     */
    suspend fun awaitPicture(least: Long = 350, every: Long = 80, eager: Long = EAGER, peek: suspend () -> IntArray?) {
        delay(least)
        var waited = 0L; var blind = 0L
        while (true) {
            val late = waited >= eager
            val gap = if (late) every * 5 else every
            val px = try { peek() } catch (e: CancellationException) { throw e } catch (_: Exception) { null }
            if (px == null) { blind += gap; if (blind >= eager) return } else { blind = 0; if (painted(px, if (late) 3 else 12)) return }
            delay(gap); waited += gap
        }
    }

    /** 小样里有没有画面。没画过的是纯黑；夜里的场景再暗，总有几处灯光、月光比这亮 */
    fun painted(px: IntArray?, dark: Int = 12): Boolean = px != null && px.count { maxOf(it shr 16 and 255, it shr 8 and 255, it and 255) > dark } * 50 >= px.size.coerceAtLeast(1)
}
