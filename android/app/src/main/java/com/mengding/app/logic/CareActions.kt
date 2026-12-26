package com.mengding.app.logic

import android.content.Context
import com.mengding.app.data.Store
import com.mengding.app.pet.Foods
import com.mengding.app.widget.Refresh

/** 一键喂食、自动食盆、相册这几样要用到手机上下文的操作（纯计算在 Feeding.kt、PetGrowth.kt） */
object CareActions {
    private fun foods(ctx: Context) = Foods.all(ctx).map {
        Feeding.Food(it.key, it.name, it.drink, it.satiety, it.hydration, it.stamina, Foods.price(it), it.favorite)
    }

    fun feedPlan(ctx: Context): Feeding.Plan = Feeding.plan(Store.cfg, foods(ctx))

    fun pick(ctx: Context, pet: com.mengding.app.data.Pet, water: Boolean): Feeding.Pick = Feeding.pick(pet, water, foods(ctx), Store.cfg.economy.pantry)

    fun feedAll(ctx: Context, plan: Feeding.Plan): String {
        var n = 0
        Store.update { st -> Feeding.apply(st, plan).also { n = it.second }.first }
        Refresh.all(ctx)
        return if (n == 0) tr("没有喂成，再试一次吧") else tr("喂好了 {0} 份，大家都很开心", n)
    }

    /** 自动食盆挂到宠物状态的补算里（PetSim），关着的时候什么都不读 */
    fun installBowl(ctx: Context) {
        val app = ctx.applicationContext
        PetSim.bowl = { st -> if (Feeding.bowlWanted(st)) Feeding.bowl(st, foods(app)) else st }
    }

    /** 新发生的事记进相册 */
    fun settleAlbum() {
        val st = Store.cfg
        if (PetGrowth.settle(st, Time.now()) !== st) Store.update { PetGrowth.settle(it, Time.now()) }
    }
}
