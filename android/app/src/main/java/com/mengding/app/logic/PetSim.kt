package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet

/**
 * 体力、饱食、水分（需求 2.6）。不在后台一直算：每次打开 App、服务每分钟心跳时，
 * 按"距离上次过了多久"一次性补算（需求 V6）。
 */
object PetSim {
    private const val STEP_H = 0.25

    /** 体力到这里算精神好：哄它睡它不肯，哄睡着的也睡到这里才醒 */
    const val RESTED = 80f

    /** 自动食盆：每补算一步看一次（CareActions.installBowl 挂上） */
    @Volatile var bowl: ((ConfigState) -> ConfigState)? = null

    /** 在部屋待着的宠物饿得、渴得慢一半，养得多也顾得过来 */
    private const val HOME_RATE = 0.5

    fun simulate(st0: ConfigState, now: Long): ConfigState {
        var st = st0
        if (st.lastSimAt == 0L) return st.copy(lastSimAt = now)
        var hours = ((now - st.lastSimAt) / 3_600_000.0).coerceAtMost(72.0)
        if (hours <= 0.0) return st.copy(lastSimAt = now)
        var t = st.lastSimAt
        val sleepStart = st.profile.sleep
        val sleepEnd = st.profile.wake
        var companionMin = 0.0
        while (hours > 1e-6) {
            val h = minOf(STEP_H, hours)
            t += (h * 3_600_000).toLong()
            hours -= h
            val userAsleep = Time.inWindow(t, sleepStart, sleepEnd)
            val doubled = t < st.doubleRecoveryUntil
            st = st.copy(pets = st.pets.map { step(it, h, it.id == st.outingId, userAsleep, doubled) })
            bowl?.let { st = it(st) }
            if (st.outingId != null && !userAsleep) companionMin += h * 60
        }
        st = st.copy(lastSimAt = now)
        if (companionMin >= 1) {
            st = Economy.companion(st, companionMin.toInt()).first
            // 陪伴经验：每 6 分钟 +1，即每小时 +10
            val exp = (companionMin / 6).toInt()
            if (exp > 0) st = st.copy(pets = st.pets.map { if (it.id == st.outingId) it.copy(exp = it.exp + exp) else it })
        }
        return st
    }

    /** 体力、饱食、水分每小时各变多少（负数是在掉） */
    data class Rates(val stamina: Double, val satiety: Double, val hydration: Double)

    /** 还没算「饿了、渴了体力额外掉」的速度；补算和状态条上的数字都从这里来，不会对不上 */
    private fun base(p: Pet, outing: Boolean, userAsleep: Boolean, doubled: Boolean): Rates {
        val home = if (outing) 1.0 else HOME_RATE
        if (p.sleeping) return Rates(12.0 * (if (doubled) 2 else 1), -1.5 * home, -2 * home)
        val half = (if (userAsleep) 0.5 else 1.0) * home
        val mult = when {
            p.stamina >= 70 -> 0.7
            p.stamina >= 30 -> 1.0
            p.stamina >= 10 -> 1.4
            else -> 1.8
        }
        // 出门的宠物在你睡觉的时段也跟着休息
        return Rates(if (outing && !userAsleep) -6.0 else 4.0 * (if (doubled) 2 else 1), -3 * mult * half, -4 * mult * half)
    }

    private fun hungry(ds: Double) = minOf(ds, 0.0) - 2

    /** 这只宠物此刻每小时的真实变化，给状态条显示。已经到头（0 或 100）还往同一边走的算 0 */
    fun rates(st: ConfigState, p: Pet, now: Long): Rates {
        val r = base(p, p.id == st.outingId, Time.inWindow(now, st.profile.sleep, st.profile.wake), now < st.doubleRecoveryUntil)
        val ds = if (!p.sleeping && (p.satiety < 20 || p.hydration < 20)) hungry(r.stamina) else r.stamina
        fun stop(v: Float, d: Double) = if ((v <= 0f && d < 0) || (v >= 100f && d > 0)) 0.0 else d
        return Rates(stop(p.stamina, ds), stop(p.satiety, r.satiety), stop(p.hydration, r.hydration))
    }

    private fun step(p: Pet, h: Double, outing: Boolean, userAsleep: Boolean, doubled: Boolean): Pet {
        val r = base(p, outing, userAsleep, doubled)
        var stamina = p.stamina.toDouble()
        val satiety = p.satiety + r.satiety * h
        val hydration = p.hydration + r.hydration * h
        var sleeping = p.sleeping
        val lulled = p.sleeping && p.lulled
        if (sleeping) {
            stamina += r.stamina * h
            if (stamina >= (if (lulled) RESTED else 30f)) sleeping = false
        } else {
            stamina += (if (satiety < 20 || hydration < 20) hungry(r.stamina) else r.stamina) * h
            if (stamina < 10) sleeping = true
        }
        return p.copy(
            stamina = stamina.coerceIn(0.0, 100.0).toFloat(),
            satiety = satiety.coerceIn(0.0, 100.0).toFloat(),
            hydration = hydration.coerceIn(0.0, 100.0).toFloat(),
            sleeping = sleeping,
            lulled = lulled && sleeping,
        )
    }

    /** 当前出门的宠物；召回后为空，部屋里的宠物不会自动重新出门。 */
    fun outing(st: ConfigState): Pet? = st.pets.firstOrNull { it.id == st.outingId }

    fun feed(p: Pet, satiety: Float = 0f, hydration: Float = 0f, exp: Int = 0) = p.copy(
        satiety = (p.satiety + satiety).coerceIn(0f, 100f),
        hydration = (p.hydration + hydration).coerceIn(0f, 100f),
        exp = p.exp + exp,
    )

    /** 宠物状态的中文描述。woken = 刚被叫醒或刚走到新场景，正陪着主人（PetFx.wokenUntil 之前），这时不能说它「正在沉睡」 */
    /** dozing = 画面上它正趴着睡（到了你的睡觉时段），这时不能说它「精神很好」 */
    fun describe(p: Pet, woken: Boolean = false, dozing: Boolean = false): String = when {
        p.sleeping && woken -> tr("困得不行，想睡一会儿")
        dozing && !p.sleeping -> tr("睡着了")
        p.sleeping && (p.lulled || p.stamina >= 30) -> tr("睡着了")   // 哄睡的，体力并没有耗尽
        p.sleeping -> tr("体力耗尽，正在沉睡")
        p.hydration < 30 -> tr("口渴了")
        p.satiety < 30 -> tr("肚子饿了")
        p.stamina < 30 -> tr("有点犯困")
        p.stamina >= 80 && p.satiety >= 60 && p.hydration >= 60 -> tr("精神很好")
        else -> tr("状态不错")
    }
}
