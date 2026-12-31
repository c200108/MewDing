package com.mengding.app.pet

import com.mengding.app.data.Settings

/** 桌面宠物没人碰时自己躲到屏幕边上：什么时候躲。时间都用开机时长，改手机时间不受影响 */
object PetHide {
    /** 设置里能选的秒数；0 = 不躲 */
    val CHOICES = listOf(0, 5, 10, 30, 60, 180)
    private const val SOON = 20_000L

    /** 现在选的秒数。以前按分钟存，没重选过就换算过来，超过 3 分钟的算 3 分钟；都没存过是 30 秒 */
    fun secs(s: Settings) = when {
        s.petHideSec >= 0 -> s.petHideSec
        s.petHideMin >= 0 -> (s.petHideMin * 60).coerceAtMost(CHOICES.last())
        else -> 30
    }

    fun due(now: Long, touched: Long, sec: Int, busy: Boolean) = sec > 0 && !busy && now - touched >= sec * 1000L

    /** 把「上次有人碰」改到这个时刻，就会在 20 秒后到点；选的比 20 秒还短，就按选的来 */
    fun soon(now: Long, sec: Int) = now - sec * 1000L + minOf(SOON, sec * 1000L)

    /** 说着话、走着路时，保证结束以后至少再留 3 秒才躲 */
    fun hold(now: Long, touched: Long, sec: Int) = maxOf(touched, now - sec * 1000L + minOf(3_000L, sec * 1000L))

    /** 隔多久看一次该不该躲：选得短就看得勤，5 秒是真的 5 秒左右 */
    fun every(sec: Int) = if (sec in 1..10) 500L else 2_000L
}
