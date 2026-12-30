package com.mengding.app.pet

/** 桌面宠物没人碰时自己躲到屏幕边上：什么时候躲。时间都用开机时长，改手机时间不受影响 */
object PetHide {
    /** 设置里能选的分钟数；0 = 不躲 */
    val CHOICES = listOf(0, 1, 3, 5, 15)
    private const val SOON = 20_000L

    fun due(now: Long, touched: Long, min: Int, busy: Boolean) = min > 0 && !busy && now - touched >= min * 60_000L

    /** 把「上次有人碰」改到这个时刻，就会在 20 秒后到点 */
    fun soon(now: Long, min: Int) = now - min * 60_000L + SOON
}
