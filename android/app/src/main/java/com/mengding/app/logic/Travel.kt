package com.mengding.app.logic

import android.content.Context
import com.mengding.app.data.Store
import com.mengding.app.widget.Refresh

/**
 * 场景传送的小门槛（4.0.25）：
 * - 走进光圈去相邻的大场景：1 萌点；
 * - 在世界地图上点地标直接过去：3 萌点。
 * 进屋、出屋（宠物部屋和每张大地图里的屋子）不收费。萌点不够就不走，给一句提示。
 */
object Travel {
    const val PORTAL_COST = 1
    const val MAP_COST = 3

    /** 不用花萌点的目的地：各间屋子（出屋回到大地图由场景自己放行，不走这里） */
    fun isFree(target: String): Boolean = Places.isRoom(target)

    fun cost(byMap: Boolean, target: String): Int = if (isFree(target)) 0 else if (byMap) MAP_COST else PORTAL_COST

    /** 从 here 直接去 target（农场总览点了别处的东西）：同一张大地图里进屋出屋不收，去别的大地图按世界地图收，直接进那边的屋子也一样 */
    fun direct(here: String, target: String): Int = if (Places.region(here) == Places.region(target)) 0 else MAP_COST

    /** 萌点够不够（只看不扣） */
    fun canAfford(points: Int, cost: Int): Boolean = points >= cost

    fun lackMessage(points: Int, cost: Int, byMap: Boolean): String =
        tr("萌点不够啦：{0}要 {1} 萌点，现在有 {2}", if (byMap) tr("世界地图传送") else tr("光圈传送"), cost, points)

    /** 扣萌点。成功返回 null，萌点不够返回提示文字 */
    fun pay(ctx: Context, cost: Int, byMap: Boolean): String? {
        if (cost <= 0) return null
        var err: String? = null
        Store.update { st ->
            Economy.spend(st, cost) ?: run { err = lackMessage(st.economy.points, cost, byMap); st }
        }
        if (err == null) Refresh.all(ctx)
        return err
    }
}
