package com.mengding.app.widget

import com.mengding.app.logic.tr

import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.widget.RemoteViews
import com.mengding.app.R
import com.mengding.app.data.Store
import com.mengding.app.logic.Actions
import com.mengding.app.logic.PetSim
import com.mengding.app.notify.Notifier
import com.mengding.app.pet.PetFx
import com.mengding.app.pet.PetService
import com.mengding.app.pet.Sprites

/** 桌面小组件：会动的宠物 + 今天喝了几杯。缩成 1×1 就是"会动的图标" */
class PetWidget : AppWidgetProvider() {
    override fun onUpdate(ctx: Context, mgr: AppWidgetManager, ids: IntArray) {
        if (com.mengding.app.logic.Consent.allowsBackground(ctx)) Store.update { PetSim.simulate(it, System.currentTimeMillis()) }
        ids.forEach { mgr.updateAppWidget(it, views(ctx, fit(mgr, it))) }
    }

    /** 拉大、缩小时重新决定放不放「喝一杯」 */
    override fun onAppWidgetOptionsChanged(ctx: Context, mgr: AppWidgetManager, id: Int, opts: android.os.Bundle) {
        mgr.updateAppWidget(id, views(ctx, fit(mgr, id)))
    }

    companion object {
        /** 放得下多少：TINY 一格宽，只写名字；LINE 名字和杯数；ROOMY 大约 2×2 以上，加进度条和「喝一杯」 */
        private enum class Fit { TINY, LINE, ROOMY }

        private fun fit(mgr: AppWidgetManager, id: Int): Fit = mgr.getAppWidgetOptions(id).let {
            val w = it.getInt(AppWidgetManager.OPTION_APPWIDGET_MIN_WIDTH)
            when {
                w in 1..99 -> Fit.TINY
                w >= 100 && it.getInt(AppWidgetManager.OPTION_APPWIDGET_MAX_HEIGHT) >= 110 -> Fit.ROOMY
                else -> Fit.LINE   // 有的桌面不报大小
            }
        }

        private fun views(ctx: Context, fit: Fit): RemoteViews {
            Sprites.init(ctx)
            val rv = RemoteViews(ctx.packageName, R.layout.widget_pet)
            val st = Store.cfg
            val pet = PetSim.outing(st)
            if (pet != null) {
                val action = PetFx.actionFor(pet, st)
                PetService.frameIds.forEachIndexed { i, id ->
                    rv.setImageViewBitmap(id, Sprites.frame(ctx, pet.species, action, i, 2, pet.worn))
                }
                rv.setInt(R.id.flipper, "setFlipInterval", Sprites.action(action).delay)
                val cups = Actions.todayWater() / st.settings.cupMl.coerceAtLeast(1)
                rv.setTextViewText(R.id.line, if (fit == Fit.TINY) pet.name else tr("{0} · 喝水 {1} 杯", pet.name, cups))
            } else {
                rv.setTextViewText(R.id.line, tr("萌叮"))
            }
            rv.setOnClickPendingIntent(R.id.root, Notifier.openApp(ctx))
            val ready = fit == Fit.ROOMY && st.profile.onboarded && com.mengding.app.logic.Consent.allowsBackground(ctx)
            rv.setViewVisibility(R.id.water, if (ready) android.view.View.VISIBLE else android.view.View.GONE)
            if (ready) {
                val total = Actions.todayWater()
                val goal = st.settings.waterGoalMl.coerceAtLeast(1)
                rv.setProgressBar(R.id.bar, goal, total.coerceAtMost(goal), false)
                rv.setTextViewText(R.id.line, "$total / ${goal}ml")
                rv.setTextViewText(R.id.drink, tr("喝一杯 {0}ml", st.settings.cupMl.coerceIn(100, 400)))
                rv.setOnClickPendingIntent(R.id.drink, Notifier.action(ctx, com.mengding.app.notify.ActionReceiver.DRINK, 0, req = 7003))
            }
            return rv
        }

        fun updateAll(ctx: Context) {
            val mgr = AppWidgetManager.getInstance(ctx)
            val ids = mgr.getAppWidgetIds(ComponentName(ctx, PetWidget::class.java))
            if (ids.isNotEmpty()) {
                // 几个小组件大小一样就共用一份，不重复画
                val made = HashMap<Fit, RemoteViews>()
                ids.forEach { id -> mgr.updateAppWidget(id, fit(mgr, id).let { f -> made.getOrPut(f) { views(ctx, f) } }) }
            }
        }
    }
}

/** 数据变了以后，统一刷新通知栏宠物、悬浮宠物和小组件 */
object Refresh {
    fun all(ctx: Context) {
        PetService.instance?.refresh()
        runCatching { PetWidget.updateAll(ctx) }
        runCatching { InfoWidgets.updateAll(ctx) }
    }
}
