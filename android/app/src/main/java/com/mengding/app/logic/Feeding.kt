package com.mengding.app.logic

import com.mengding.app.data.ConfigState
import com.mengding.app.data.Pet

/** 一键喂食和自动食盆的纯计算：先用库存，库存不够再（一键喂食时）花萌点 */
object Feeding {
    /** 从 pet/Foods.kt 来的一样吃的；price 是今天的单价 */
    data class Food(val key: String, val name: String, val drink: Boolean, val satiety: Int, val hydration: Int, val stamina: Int, val price: Int, val favorite: List<String>)

    data class Serve(val petId: String, val food: Food, val fromStock: Boolean)

    data class Plan(val serves: List<Serve>, val pets: Int, val stillHungry: Int) {
        val cost: Int get() = serves.filter { !it.fromStock }.sumOf { it.food.price }
        val stock: Int get() = serves.count { it.fromStock }
        val bought: Int get() = serves.count { !it.fromStock }
    }

    /** 低于这个数算该喂了；喂到 FULL 就停 */
    const val HUNGRY = 60f
    const val FULL = 80f
    /** 自动食盆：低于这个数才自己去吃 */
    const val BOWL_AT = 40f

    fun needs(p: Pet) = p.satiety < HUNGRY || p.hydration < HUNGRY

    /** 吃一份：和手动喂食同样的数值（最爱的 +10、体力 +2，经验 5 / 8）。自动食盆不加经验 */
    fun eat(p: Pet, f: Food, exp: Boolean = true): Pet {
        val fav = p.species in f.favorite
        val bonus = if (fav) 10f else 0f
        return PetSim.feed(p, satiety = f.satiety + if (f.drink) 0f else bonus, hydration = f.hydration + if (f.drink) bonus else 0f, exp = if (!exp) 0 else if (fav) 8 else 5)
            .let { it.copy(stamina = (it.stamina + f.stamina + if (fav) 2f else 0f).coerceIn(0f, 100f)) }
    }

    /** 从库存里挑一样：能补上缺的那项，最爱的优先，其次浪费最少的 */
    private fun fromPantry(p: Pet, water: Boolean, foods: List<Food>, pantry: Map<String, Int>): Food? {
        val gap = FULL - if (water) p.hydration else p.satiety
        return foods.filter { (pantry[it.key] ?: 0) > 0 && it.drink == water && gain(it, water) > 0 }
            .minWithOrNull(compareBy({ if (p.species in it.favorite) 0 else 1 }, { kotlin.math.abs(gain(it, water) - gap) }, { it.price }, { it.key }))
    }

    /** 到这个数算饱了，再喂就是白费 */
    const val STUFFED = 95f
    data class Pick(val full: Boolean, val food: Food?)

    /** 桌面宠物转盘的喂食、饮水：只用库存，最爱的优先；饱了不喂 */
    fun pick(p: Pet, water: Boolean, foods: List<Food>, pantry: Map<String, Int>): Pick =
        if ((if (water) p.hydration else p.satiety) >= STUFFED) Pick(true, null) else Pick(false, fromPantry(p, water, foods, pantry))

    /** 花萌点时挑最划算的（每点补得最多的） */
    private fun cheapest(water: Boolean, foods: List<Food>, points: Int): Food? =
        foods.filter { it.drink == water && gain(it, water) > 0 && it.price in 1..points }
            .maxWithOrNull(compareBy({ gain(it, water).toFloat() / it.price }, { -it.price }, { it.key }))

    private fun gain(f: Food, water: Boolean) = if (water) f.hydration else f.satiety

    /** 给所有饿了、渴了的宠物排一份喂食单；最需要的先喂。萌点不够就能喂几份算几份 */
    fun plan(st: ConfigState, foods: List<Food>): Plan {
        val pantry = st.economy.pantry.toMutableMap()
        var points = st.economy.points
        val hungry = st.pets.filter { needs(it) }.sortedBy { minOf(it.satiety, it.hydration) }
        val out = ArrayList<Serve>()
        var left = 0
        for (p0 in hungry) {
            var p = p0
            for (water in listOf(false, true)) {
                if ((if (water) p0.hydration else p0.satiety) >= HUNGRY) continue
                var guard = 0
                while ((if (water) p.hydration else p.satiety) < FULL && guard++ < 12) {
                    val own = fromPantry(p, water, foods, pantry)
                    val f = own ?: cheapest(water, foods, points) ?: break
                    if (own != null) pantry[f.key] = pantry.getValue(f.key) - 1 else points -= f.price
                    out += Serve(p.id, f, own != null)
                    p = eat(p, f)
                }
            }
            if (needs(p)) left++
        }
        return Plan(out, hungry.size, left)
    }

    /** 照喂食单喂。单子是刚算的，中间如果萌点或库存变了，对不上的那份跳过 */
    fun apply(st0: ConfigState, plan: Plan): Pair<ConfigState, Int> {
        var st = Economy.freshDaily(st0)
        var done = 0
        for (s in plan.serves) {
            if (st.pets.none { it.id == s.petId }) continue
            val have = st.economy.pantry[s.food.key] ?: 0
            st = when {
                s.fromStock && have > 0 -> st.copy(economy = st.economy.copy(pantry = st.economy.pantry + (s.food.key to have - 1)))
                s.fromStock -> continue
                else -> Economy.spend(st, s.food.price) ?: continue
            }
            st = st.copy(pets = st.pets.map { if (it.id == s.petId) eat(it, s.food) else it })
            done++
        }
        return st.copy(daily = st.daily.copy(feeds = st.daily.feeds + done)) to done
    }

    /** 食盆这会儿用不用得上。补算是一刻钟一步地走，先看这个，省得每步都把食物表排一遍 */
    fun bowlWanted(st: ConfigState): Boolean = st.settings.autoBowl && st.economy.pantry.values.any { it > 0 } &&
        st.pets.any { it.id != st.outingId && !it.sleeping && (it.satiety < BOWL_AT || it.hydration < BOWL_AT) }

    /** 自动食盆：在部屋、醒着、饿了或渴了的宠物，自己吃一份库存。只用库存，不花萌点 */
    fun bowl(st: ConfigState, foods: List<Food>): ConfigState {
        if (!bowlWanted(st)) return st
        val pantry = st.economy.pantry.toMutableMap()
        var changed = false
        val pets = st.pets.map { p0 ->
            if (p0.id == st.outingId || p0.sleeping) return@map p0
            var p = p0
            for (water in listOf(false, true)) {
                if ((if (water) p.hydration else p.satiety) >= BOWL_AT) continue
                val f = fromPantry(p, water, foods, pantry) ?: continue
                pantry[f.key] = pantry.getValue(f.key) - 1
                p = eat(p, f, exp = false); changed = true
            }
            p
        }
        return if (!changed) st else st.copy(pets = pets, economy = st.economy.copy(pantry = pantry))
    }
}
