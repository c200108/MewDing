package com.mengding.app.notify

import com.mengding.app.logic.tr

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.mengding.app.logic.Actions
import com.mengding.app.notify.Reminders.Kind
import com.mengding.app.pet.PetService

/** 闹钟到点 */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        if (!com.mengding.app.logic.Consent.allowsBackground(ctx)) return
        if (intent.action == FocusTimer.END) { FocusTimer.resume(ctx); return }
        Reminders.fire(ctx)
        com.mengding.app.widget.Refresh.all(ctx)   // 「下次提醒」小组件换成下一条
        com.mengding.app.data.Store.flush()
    }
}

/** 开机、升级、改时区、改时间后重新排提醒，并恢复常驻宠物 */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(ctx: Context, intent: Intent) {
        // 没同意协议（全新安装后还没打开过、不同意后撤回）：开机、升级都不自启
        if (!com.mengding.app.logic.Consent.allowsBackground(ctx)) return
        Reminders.reschedule(ctx)
        FocusTimer.resume(ctx)
        com.mengding.app.data.Store.flush()
        if (intent.action == Intent.ACTION_BOOT_COMPLETED || intent.action == Intent.ACTION_MY_PACKAGE_REPLACED) {
            PetService.sync(ctx)
        }
    }
}

/** 通知上的按钮 */
class ActionReceiver : BroadcastReceiver() {
    companion object {
        const val DRINK = "com.mengding.app.DRINK"
        const val SNOOZE = "com.mengding.app.SNOOZE"
        const val WATER_OFF = "com.mengding.app.WATER_OFF"
        const val ATE = "com.mengding.app.ATE"
        const val SLEEP = "com.mengding.app.SLEEP"
        const val WAKE = "com.mengding.app.WAKE"
        const val PET = "com.mengding.app.PET"
        const val CUSTOM_DONE = "com.mengding.app.CUSTOM_DONE"
        const val CUSTOM_SKIP = "com.mengding.app.CUSTOM_SKIP"
    }

    override fun onReceive(ctx: Context, intent: Intent) {
        if (!com.mengding.app.logic.Consent.allowsBackground(ctx)) return
        val id = intent.getIntExtra("id", 0)
        val extra = intent.getStringExtra("extra") ?: ""
        val msg: String? = when (intent.action) {
            DRINK -> Actions.drink(ctx, fromReminder = id != 0)
            SNOOZE -> {
                val parts = extra.split("|", limit = 2)
                val kind = parts[0]
                val minutes = if (kind == Kind.WATER.name || kind == Kind.CUSTOM.name) 10 else 15
                Actions.snooze(ctx, kind, minutes, parts.getOrElse(1) { "" })
                tr("{0} 分钟后再提醒你", minutes)
            }
            WATER_OFF -> { Actions.waterOffToday(ctx); tr("今天不再提醒喝水") }
            ATE -> com.mengding.app.logic.Meals.unpack(extra).let { (label, day) -> Actions.eat(ctx, label, fromReminder = true, on = day) }
            SLEEP -> Actions.goSleep(ctx, fromReminder = true)
            WAKE -> Actions.wakeUp(ctx, extra.toIntOrNull() ?: 2)
            PET -> Actions.petPet(ctx)
            CUSTOM_DONE -> extra.split("|", limit = 2).let { Actions.customDone(ctx, it[0], it.getOrNull(1)?.ifBlank { null }, fromReminder = true) }
            CUSTOM_SKIP -> Actions.customSkip(ctx, extra)
            else -> null
        }
        Notifier.cancel(ctx, id)
        com.mengding.app.data.Store.flush()   // 广播处理完进程可能马上被收走，也要等写完才知道存没存上
        val shown = if (msg != null && com.mengding.app.data.Store.saveFailed.value) com.mengding.app.ui.SAVE_FAILED else msg
        shown?.let { com.mengding.app.ui.MdToasts.anywhere(ctx, it) }
    }
}
