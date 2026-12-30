package com.mengding.app.logic

import com.mengding.app.R

/** 呼吸圆：吸 4 秒、停 2 秒、呼 6 秒，一直循环 */
object Breath {
    enum class Step(val ms: Int) { IN(4000), HOLD(2000), OUT(6000) }
    const val CYCLE = 12_000

    /** size：0 = 最小，1 = 最大；left：这一步还剩几秒 */
    class At(val step: Step, val size: Float, val left: Int)

    fun at(ms: Long): At {
        var t = (ms % CYCLE).toInt()
        for (s in Step.entries) {
            if (t < s.ms) {
                val k = t / s.ms.toFloat()
                val e = k * k * (3 - 2 * k)
                return At(s, when (s) { Step.IN -> e; Step.HOLD -> 1f; Step.OUT -> 1 - e }, (s.ms - t + 999) / 1000)
            }
            t -= s.ms
        }
        return At(Step.IN, 0f, 4)
    }
}

/** 睡前声音：四条真实录音（公有领域，来源写在开源许可页），放在安装包里，不联网 */
object SootheSound {
    /** res：res/raw 里的 Ogg Opus，48 kHz 立体声，正好 90 秒、首尾接得上。gain：几条响度不一样，听过再调；1 = 原样 */
    enum class Kind(val res: Int, val gain: Float = 1f) {
        RAIN(R.raw.sleep_rain), WAVES(R.raw.sleep_sea), FIRE(R.raw.sleep_fire), WIND(R.raw.sleep_wind)
    }

    const val RATE = 48_000
    const val CHANNELS = 2
    /** 一遍有多少个采样点（每声道） */
    const val LOOP = 90 * RATE

    /** 最后 [FADE] 毫秒慢慢变轻，直到没有 */
    const val FADE = 60_000L
    fun volume(leftMs: Long): Float = (leftMs / FADE.toFloat()).coerceIn(0f, 1f).let { it * it }
}
