package com.mengding.app.logic

import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin
import kotlin.random.Random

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

/** 现算的环境声，不带任何音频文件。单声道 16 位，一段一段往外给 */
class SootheSound(private val kind: Kind, seed: Int = 7) {
    enum class Kind { RAIN, WAVES, FIRE, WIND }

    companion object {
        const val RATE = 22_050

        /** 最后 [FADE] 毫秒慢慢变轻，直到没有 */
        const val FADE = 60_000L
        fun volume(leftMs: Long): Float = (leftMs / FADE.toFloat()).coerceIn(0f, 1f).let { it * it }
    }

    private val rnd = Random(seed)
    private var n = 0L
    private var low = 0f
    private var low2 = 0f
    private var deep = 0f
    private var crack = 0f
    private var crackFade = 0f
    private var dropAt = 0
    private var dropHz = 0f
    private var dropAge = 0

    private fun noise() = rnd.nextFloat() * 2 - 1

    /** 慢慢起伏的 0～1，几个不成倍数的周期叠在一起，听不出循环 */
    private fun drift(a: Double, b: Double): Float {
        val t = n / RATE.toDouble()
        return (0.5 + 0.3 * sin(2 * PI * t / a) + 0.2 * sin(2 * PI * t / b + 1)).toFloat()
    }

    private fun next(): Float {
        n++
        val w = noise()
        return when (kind) {
            Kind.RAIN -> {
                low += 0.35f * (w - low); deep += 0.02f * (w - deep)
                if (--dropAt <= 0) { dropAt = RATE / 40 + rnd.nextInt(RATE / 6); dropHz = 900 + rnd.nextFloat() * 1600; dropAge = 0 }
                val age = dropAge++ / RATE.toFloat()
                (low - deep) * 0.34f + 0.05f * exp(-age * 90f) * sin(2 * PI.toFloat() * dropHz * age)
            }
            Kind.WAVES -> {
                val t = n / RATE.toDouble()
                val s = (0.5 + 0.5 * sin(2 * PI * t / 9.5 - PI / 2)).toFloat()
                val swell = s * s * (0.7f + 0.3f * drift(31.0, 53.0))
                low += (0.05f + 0.22f * swell) * (w - low); deep += 0.012f * (w - deep)
                low * (0.10f + 0.75f * swell) + deep * 1.1f
            }
            Kind.FIRE -> {
                low += 0.03f * (w - low); deep += 0.01f * (low - deep)
                if (rnd.nextInt(RATE / 9) == 0) { crackFade = 0.25f + rnd.nextFloat() * 0.55f; crack = 0.985f - rnd.nextFloat() * 0.02f }
                crackFade *= crack
                (low - deep) * (1.3f + 0.5f * drift(3.7, 7.1)) + w * crackFade * 0.55f
            }
            Kind.WIND -> {
                val g = drift(11.0, 23.0)
                val k = 0.015f + 0.06f * g
                low += k * (w - low); low2 += k * (low - low2); deep += 0.004f * (low2 - deep)
                (low2 - deep) * (1.6f + 2.2f * g)
            }
        }
    }

    fun fill(out: ShortArray) { for (i in out.indices) out[i] = (next().coerceIn(-1f, 1f) * 24_000).toInt().toShort() }
}
